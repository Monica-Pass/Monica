package design.monica.details.swipedesign

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

// Distance is measured in logical coordinates. The first fifth tracks the finger 1:1.
// Beyond that point the slope falls continuously from 1 towards 0.
private fun stretch(distance: Float, threshold: Float): Float {
    val excess = abs(distance) - threshold
    if (excess <= 0f) return distance
    return distance.sign * (threshold + excess / (1f + excess / threshold))
}

@Composable
internal fun SwipeActionCard(
    shape: Shape,
    deleteLabel: String,
    selectionLabel: String,
    selected: Boolean,
    motionEnabled: Boolean,
    onDeleteRequest: (() -> Unit)?,
    onToggleSelection: (() -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val delete by rememberUpdatedState(onDeleteRequest)
    val select by rememberUpdatedState(onToggleSelection)
    val latestSelected by rememberUpdatedState(selected)
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val haptics = LocalHapticFeedback.current
    var width by remember { mutableIntStateOf(0) }
    val threshold = width * .2f
    val canDelete = onDeleteRequest != null
    val canSelect = onToggleSelection != null
    val offset = remember(width, direction, motionEnabled, canDelete, canSelect) { mutableFloatStateOf(0f) }
    var actionReady by remember(offset) { mutableStateOf(false) }
    var deselecting by remember(offset) { mutableStateOf(selected) }
    val side by remember(offset) { derivedStateOf { offset.floatValue.sign } }
    Box(
        modifier.fillMaxWidth().onSizeChanged { width = it.width }.clip(shape)
            .semantics {
                customActions = buildList {
                    if (canSelect) add(CustomAccessibilityAction(selectionLabel) { select?.invoke(); true })
                    if (canDelete) add(CustomAccessibilityAction(deleteLabel) { delete?.invoke(); true })
                }
            }
            .pointerInput(offset) {
                if (width == 0 || !(canSelect || canDelete)) return@pointerInput
                kotlinx.coroutines.coroutineScope {
                    var returning: Job? = null
                    fun settle(velocity: Float, requestDelete: Boolean = false) {
                        returning?.cancel()
                        val start = offset.floatValue
                        if (!motionEnabled || start == 0f) {
                            actionReady = false
                            offset.floatValue = 0f
                            if (requestDelete) delete?.invoke()
                            return
                        }
                        // Don't expose the opposite action on the tail of the spring.
                        val limit = abs(start) * 12f
                        returning = launch {
                            // Let the card travel home before creating the dialog window.
                            // A new drag cancels this job and any still-pending request.
                            AnimationState(
                                initialValue = start,
                                initialVelocity = velocity.coerceIn(-limit, limit),
                            ).animateTo(
                                targetValue = 0f,
                                animationSpec = spring(dampingRatio = .89f, stiffness = 395f, visibilityThreshold = .35f),
                            ) {
                                offset.floatValue = start.sign * (value * start.sign).coerceAtLeast(0f)
                                if (abs(offset.floatValue) <= 2f) cancelAnimation()
                            }
                            actionReady = false
                            offset.floatValue = 0f
                            if (requestDelete) {
                                withFrameNanos { }
                                delete?.invoke()
                            }
                        }
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val tracker = VelocityTracker()
                        tracker.addPosition(down.uptimeMillis, down.position)
                        val slop = viewConfiguration.touchSlop
                        var tracking = false
                        var origin = 0f
                        var armed = 0f
                        while (true) {
                            val change = awaitPointerEvent().changes.singleOrNull()
                            if (change == null || change.id != down.id || change.isConsumed) {
                                if (tracking) {
                                    actionReady = false
                                    settle(0f)
                                }
                                break
                            }
                            tracker.addPosition(change.uptimeMillis, change.position)
                            if (!change.pressed) {
                                if (tracking) {
                                    val displacement = offset.floatValue
                                    val velocity = tracker.calculateVelocity().x * direction
                                    val slope = 1f - ((abs(displacement) - threshold) / threshold).coerceIn(0f, 1f)
                                    val commit = actionReady
                                    settle(velocity * slope * slope, requestDelete = commit && displacement < 0f)
                                    if (commit && displacement > 0f) select?.invoke()
                                }
                                break
                            }
                            val delta = change.position - down.position
                            val dx = delta.x * direction
                            if (!tracking) {
                                if (abs(delta.y) > slop && abs(delta.y) * 1.4f >= abs(dx)) break
                                if (abs(dx) <= slop || abs(dx) <= abs(delta.y) * 1.4f) continue
                                if ((dx < 0f && !canDelete) || (dx > 0f && !canSelect)) break
                                tracking = true
                                deselecting = latestSelected
                                returning?.cancel()
                                val current = offset.floatValue
                                val extra = (abs(current) - threshold).coerceIn(0f, threshold * .95f)
                                val raw = current + current.sign * extra * extra / (threshold - extra)
                                origin = raw - dx.sign * slop
                            }
                            change.consume()
                            val raw = origin + dx
                            val distance = when {
                                raw < 0f && !canDelete -> 0f
                                raw > 0f && !canSelect -> 0f
                                else -> stretch(raw, threshold)
                            }
                            val travel = (abs(dx) - slop).coerceAtLeast(0f)
                            offset.floatValue = distance
                            val progress = minOf(abs(distance), travel) / threshold
                            actionReady = progress >= 1f && distance.sign == dx.sign
                            if (progress < .85f) armed = 0f
                            if (actionReady && armed != distance.sign) {
                                armed = distance.sign
                                haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                            }
                        }
                    }
                }
            },
    ) {
        if (side != 0f) {
            val destructive = side < 0f
            SwipeActionReveal(
                revealPx = { abs(offset.floatValue) }, thresholdPx = threshold,
                icon = when {
                    destructive -> Icons.Rounded.Delete
                    deselecting -> Icons.Rounded.Remove
                    else -> Icons.Rounded.Check
                },
                destructive = destructive, armed = actionReady, motionEnabled = motionEnabled, modifier = Modifier.matchParentSize(),
            )
        }
        Box(Modifier.fillMaxWidth().graphicsLayer { translationX = offset.floatValue * direction }.clip(shape)) {
            content()
        }
    }
}
