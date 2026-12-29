package takagi.ru.monica.ui.gestures

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import takagi.ru.monica.R
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign


private fun stretch(distance: Float, threshold: Float): Float {
    val excess = abs(distance) - threshold
    if (excess <= 0f) return distance
    return distance.sign * (threshold + excess / (1f + excess / threshold))
}

@Composable
fun SwipeActions(
    onSwipeLeft: () -> Unit,
    onSwipeRight: () -> Unit,
    isSwiped: Boolean = false,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    allowSwipeLeft: Boolean = true,
    allowSwipeRight: Boolean = true,
    cardShape: Shape = RoundedCornerShape(16.dp),
    leftActionLabel: String = stringResource(R.string.swipe_action_delete),
    leftActionIcon: ImageVector = Icons.Rounded.Delete,
    leftActionColor: Color = MaterialTheme.colorScheme.errorContainer,
    leftActionContentColor: Color = MaterialTheme.colorScheme.onErrorContainer,
    content: @Composable () -> Unit
) {
    val canInteract = takagi.ru.monica.ui.password.LocalKeePassListInteraction.current
    val shape = cardShape
    val deleteLabel = leftActionLabel
    val selectionLabel = stringResource(R.string.swipe_action_select)
    val motionEnabled = takagi.ru.monica.ui.components.localExpressiveMotionEnabled()
    val interactive = enabled && canInteract()
    val selected = isSwiped && !allowSwipeLeft
    val latestSelected by rememberUpdatedState(selected)
    val canDelete = interactive && !isSwiped && allowSwipeLeft
    val canSelect = interactive && (!isSwiped || selected) && allowSwipeRight
    val delete by rememberUpdatedState<(() -> Unit)?>(if (canDelete) ({ if (canInteract()) onSwipeLeft() }) else null)
    val select by rememberUpdatedState<(() -> Unit)?>(if (canSelect) ({ if (canInteract()) onSwipeRight() }) else null)
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val haptics = takagi.ru.monica.ui.haptic.rememberHapticFeedback()
    var width by remember { mutableIntStateOf(0) }
    // Only a resize needs to cancel a gesture. The first measurement should not recompose every row.
    var resizeGeneration by remember { mutableIntStateOf(0) }
    val offset = remember(resizeGeneration, direction, motionEnabled, interactive) { mutableFloatStateOf(0f) }
    val returnScope = key(offset) { rememberCoroutineScope() }
    var returning by remember(offset) { mutableStateOf<Job?>(null) }
    var actionReady by remember(offset) { mutableStateOf(false) }
    var deselecting by remember(offset) { mutableStateOf(selected) }
    DisposableEffect(offset, canDelete, canSelect) {
        onDispose {
            if (offset.floatValue <= 0f || returning?.isActive != true) {
                returning?.cancel()
                actionReady = false
                offset.floatValue = 0f
            }
        }
    }
    val side by remember(offset) { derivedStateOf { offset.floatValue.sign } }
    Box(
        modifier.fillMaxWidth().onSizeChanged {
            if (width != 0 && width != it.width) resizeGeneration++
            width = it.width
        }.clip(shape)
            .semantics {
                customActions = buildList {
                    if (canSelect) add(CustomAccessibilityAction(selectionLabel) { select?.invoke(); true })
                    if (canDelete) add(CustomAccessibilityAction(deleteLabel) { delete?.invoke(); true })
                }
            }
            .pointerInput(offset, canDelete, canSelect) {
                if (size.width == 0 || !(canSelect || canDelete)) return@pointerInput
                val threshold = size.width * .2f
                fun settle(velocity: Float, requestDelete: Boolean = false) {
                    returning?.cancel()
                    val start = offset.floatValue
                    if (!motionEnabled || start == 0f) {
                        actionReady = false
                        offset.floatValue = 0f
                        if (requestDelete) delete?.invoke()
                        return
                    }

                    val limit = abs(start) * 12f
                    returning = returnScope.launch {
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
                            haptics.performPullThreshold()
                        }
                    }
                }
            },
    ) {
        if (side != 0f) {
            val destructive = side < 0f
            SwipeActionReveal(
                revealPx = { abs(offset.floatValue) }, thresholdPx = width * .2f,
                icon = when {
                    destructive -> leftActionIcon
                    deselecting -> Icons.Rounded.Remove
                    else -> Icons.Rounded.Check
                },
                actionColor = leftActionColor, actionContent = leftActionContentColor,
                destructive = destructive, armed = actionReady, motionEnabled = motionEnabled, modifier = Modifier.matchParentSize(),
            )
        }
        Box(Modifier.fillMaxWidth().graphicsLayer { translationX = offset.floatValue * direction }.clip(shape)) {
            content()
        }
    }
}
