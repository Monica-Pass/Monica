package takagi.ru.monica.ui.cardwallet

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import takagi.ru.monica.ui.animation.HighRefreshDuringMotion
import takagi.ru.monica.ui.components.localExpressiveMotionEnabled

internal class WalletDetailMotion(
    val onBounds: (Rect) -> Unit,
    val onPull: (Float) -> Unit,
    val onRelease: (close: Boolean, velocity: Float) -> Unit,
    val showHero: () -> Boolean,
    val contentProgress: () -> Float,
)

internal val LocalWalletDetailMotion = staticCompositionLocalOf<WalletDetailMotion?> { null }

/** Bring in the contents of an already measured tile without moving its background. */
@Composable
internal fun Modifier.walletDetailFieldEntrance(): Modifier {
    val motion = LocalWalletDetailMotion.current ?: return this
    return graphicsLayer { clip = true }.graphicsLayer {
        val progress = smoothStackProgress((motion.contentProgress() - 0.48f) / 0.52f)
        // The tile is already measured. Reveal its contents from behind the upper edge.
        translationY = -minOf(size.height * 0.45f, 40.dp.toPx()) * (1f - progress)
        alpha = smoothStackProgress(progress * 2.5f)
    }
}

/** Standalone routes have no deck to drive the top bar and actions during a pull. */
internal class WalletDetailPull {
    var offset by mutableFloatStateOf(0f)
    var returning: Job? = null

    val controls = Modifier.graphicsLayer {
        alpha = 1f - smoothStackProgress(offset / 80.dp.toPx())
    }
}

@Composable
internal fun Modifier.walletDetailDrag(
    scroll: ScrollState,
    onBack: () -> Unit,
    pull: WalletDetailPull = remember { WalletDetailPull() },
): Modifier {
    val latestBack by rememberUpdatedState(onBack)
    val maxWidthPx = with(LocalDensity.current) { 520.dp.toPx() }
    val stackMotion = LocalWalletDetailMotion.current
    val latestMotion by rememberUpdatedState(stackMotion)
    val motionEnabled = stackMotion == null && localExpressiveMotionEnabled()
    val scope = rememberCoroutineScope()
    val moving by remember(pull) { derivedStateOf { pull.offset > 0.5f } }
    HighRefreshDuringMotion(motionEnabled && moving)
    val face = if (stackMotion != null) {
        Modifier.onGloballyPositioned { coordinates ->
            val width = coordinates.size.width.toFloat().coerceAtMost(maxWidthPx)
            val position = coordinates.positionInWindow()
            val left = position.x + (coordinates.size.width - width) / 2f
            stackMotion.onBounds(Rect(left, position.y, left + width, position.y + width / CardFaceImageProcessor.CARD_ASPECT_RATIO))
        }.graphicsLayer { alpha = if (stackMotion.showHero()) 1f else 0f }
    } else Modifier.zIndex(1f).graphicsLayer {
        // Keep the glyphs at their resting scale throughout a standalone pull and rebound.
        translationY = if (motionEnabled) pull.offset else 0f
    }
    // Measure gestures in the stationary parent, outside the translated card layer.
    return pointerInput(scroll, stackMotion != null, pull, motionEnabled) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (scroll.value != 0 || scroll.isScrollInProgress) return@awaitEachGesture
            val tracker = VelocityTracker()
            var offset = 0f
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
            if (motionEnabled) {
                pull.returning?.cancel()
                offset += pull.offset
                pull.offset = offset
            }
            latestMotion?.onPull?.invoke(offset)
            var close = false
            var velocityY = 0f
            try {
                val released = verticalDrag(start.id) { change ->
                    val dy = change.positionChange().y
                    // A layered card may return much farther than its own height.
                    val distance = (offset + dy).coerceAtLeast(0f)
                    offset = if (latestMotion == null) distance.coerceAtMost(size.height.toFloat()) else distance
                    if (motionEnabled) pull.offset = offset
                    latestMotion?.onPull?.invoke(offset)
                    tracker.addPosition(change.uptimeMillis, Offset(0f, offset))
                    change.consume()
                }
                if (released) {
                    velocityY = tracker.calculateVelocity().y
                    val distanceThreshold = 80.dp.toPx()
                    val flingDistanceThreshold = 28.dp.toPx()
                    val flingVelocityThreshold = 550.dp.toPx()
                    close = offset > distanceThreshold ||
                        (offset > flingDistanceThreshold && velocityY > flingVelocityThreshold)
                }
            } finally {
                val motion = latestMotion
                when {
                    motion != null -> motion.onRelease(close, velocityY)
                    // Keep the card at the release point until the outgoing route disappears.
                    close -> latestBack()
                    motionEnabled -> pull.returning = scope.launch {
                        animate(pull.offset, 0f, animationSpec = spring(dampingRatio = 1f, stiffness = 360f)) { value, _ ->
                            pull.offset = value
                        }
                    }
                }
            }
        }
    }.then(face)
}
