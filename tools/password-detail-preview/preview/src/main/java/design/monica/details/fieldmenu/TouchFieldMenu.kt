package design.monica.details.fieldmenu

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.launch

private class PressLocation {
    var coordinates: LayoutCoordinates? = null
    var point: IntOffset? = null
}

/**
 * Observe the pointer before foundation handles it. Foundation still owns the gesture, indication,
 * cancellation, keyboard and accessibility click. No pointer is consumed by the observation.
 */
@Composable
fun Modifier.touchFieldMenuTrigger(
    label: String,
    hapticsEnabled: Boolean,
    onOpen: (IntOffset) -> Unit,
    allowLongPress: Boolean = false,
): Modifier {
    val location = remember { PressLocation() }
    val latestOpen by rememberUpdatedState(onOpen)
    val haptic = LocalHapticFeedback.current

    val activate: () -> Unit = {
        val coordinates = location.coordinates
        if (coordinates?.isAttached == true) {
            // No active pointer for a keyboard/accessibility action; use this trigger's center.
            val anchor = location.point ?: coordinates.localToWindow(
                Offset(coordinates.size.width / 2f, coordinates.size.height / 2f),
            ).round()
            location.point = null
            if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
            latestOpen(anchor)
        }
    }
    return onGloballyPositioned { location.coordinates = it }
        .pointerInput(location) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val coordinates = location.coordinates
                location.point = coordinates?.takeIf { it.isAttached }?.localToWindow(down.position)?.round()
                try {
                    // Observe only. A consumed press/down is normal for an actual clickable.
                    // When the pointers lift, let the Main-pass click read the point first.
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                    } while (event.changes.any { it.pressed })
                    awaitPointerEvent(PointerEventPass.Final)
                } finally {
                    location.point = null
                }
            }
        }
        .combinedClickable(
            role = Role.Button,
            onClickLabel = label,
            onLongClickLabel = label.takeIf { allowLongPress },
            onLongClick = activate.takeIf { allowLongPress },
            hapticFeedbackEnabled = false,
            onClick = activate,
        )
}

internal data class FieldMenuPlacement(val offset: IntOffset, val origin: TransformOrigin)

/** All inputs and output share the host-window physical pixel coordinate space. */
internal fun placeFieldMenu(
    point: IntOffset,
    safe: IntRect,
    menu: IntSize,
    layoutDirection: LayoutDirection,
    gap: Int,
    insetFromLeadingEdge: Int,
): FieldMenuPlacement {
    val maxX = (safe.right - menu.width).coerceAtLeast(safe.left)
    val maxY = (safe.bottom - menu.height).coerceAtLeast(safe.top)
    val leading = if (layoutDirection == LayoutDirection.Ltr) insetFromLeadingEdge else menu.width - insetFromLeadingEdge
    val x = (point.x - leading).coerceIn(safe.left, maxX)
    val below = point.y + gap
    val above = point.y - gap - menu.height
    val preferBelow = below <= maxY || (above < safe.top && safe.bottom - point.y >= point.y - safe.top)
    val y = (if (preferBelow) below else above).coerceIn(safe.top, maxY)
    return FieldMenuPlacement(
        offset = IntOffset(x, y),
        origin = TransformOrigin(
            pivotFractionX = ((point.x - x) / menu.width.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f),
            pivotFractionY = ((point.y - y) / menu.height.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f),
        ),
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TouchFieldMenu(
    anchor: IntOffset,
    title: String,
    groups: List<List<PreviewFieldAction>>,
    reduceMotion: Boolean,
    onDismiss: () -> Unit,
    onAction: (PreviewFieldAction) -> Unit,
) {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val window = LocalWindowInfo.current.containerSize
    val configuration = LocalConfiguration.current
    val insets = WindowInsets.safeDrawing
    val margin = with(density) { 8.dp.roundToPx() }
    val gap = with(density) { 6.dp.roundToPx() }
    val leading = with(density) { 24.dp.roundToPx() }
    val left = insets.getLeft(density, direction) + margin
    val top = insets.getTop(density) + margin
    val right = insets.getRight(density, direction) + margin
    val bottom = insets.getBottom(density) + margin
    val windowWidth = window.width.takeIf { it > 0 } ?: with(density) { configuration.screenWidthDp.dp.roundToPx() }
    val windowHeight = window.height.takeIf { it > 0 } ?: with(density) { configuration.screenHeightDp.dp.roundToPx() }
    val preferredWidth = if (density.fontScale >= 1.5f) 260.dp else 236.dp
    val width = with(density) { (windowWidth - left - right).coerceAtLeast(1).toDp().coerceAtMost(preferredWidth) }
    val height = with(density) { (windowHeight - top - bottom).coerceAtLeast(1).toDp() }
    val latestDismiss by rememberUpdatedState(onDismiss)
    val latestAction by rememberUpdatedState(onAction)
    var accepted by remember(anchor) { mutableStateOf(false) }
    fun dismiss() {
        if (accepted) return
        accepted = true
        latestDismiss()
    }

    val showMotion = !reduceMotion && ValueAnimator.areAnimatorsEnabled()
    val spatial = remember(anchor, showMotion) { Animatable(if (showMotion) 0f else 1f) }
    val opacity = remember(anchor, showMotion) { Animatable(if (showMotion) 0f else 1f) }
    val motion = remember { MotionScheme.expressive() }
    var origin by remember(anchor) { mutableStateOf(TransformOrigin.Center) }
    val provider = remember(anchor, left, top, right, bottom, gap, leading) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize,
            ): IntOffset {
                val safe = IntRect(left, top, (windowSize.width - right).coerceAtLeast(left),
                    (windowSize.height - bottom).coerceAtLeast(top))
                val placement = placeFieldMenu(anchor, safe, popupContentSize, layoutDirection, gap, leading)
                origin = placement.origin
                return placement.offset
            }
        }
    }
    LaunchedEffect(anchor, showMotion) {
        if (showMotion) {
            launch { spatial.animateTo(1f, motion.fastSpatialSpec()) }
            launch { opacity.animateTo(1f, motion.fastEffectsSpec()) }
        }
    }

    Popup(
        popupPositionProvider = provider,
        onDismissRequest = ::dismiss,
        properties = PopupProperties(focusable = true),
    ) {
        CompositionLocalProvider(LocalDensity provides density, LocalLayoutDirection provides direction) {
            Box(
                Modifier.width(width).heightIn(max = height)
                    .graphicsLayer {
                        val progress = spatial.value.coerceIn(0f, 1.035f)
                        scaleX = .9f + .1f * progress
                        scaleY = .79f + .21f * progress
                        alpha = opacity.value.coerceIn(0f, 1f)
                        transformOrigin = origin
                    }
                    .semantics { testTagsAsResourceId = true; paneTitle = title }
                    .testTag("field_menu_popup"),
            ) {
                FieldActionsMenuContent(
                    groups = groups,
                    onAction = { item ->
                        if (!accepted) {
                            dismiss()
                            latestAction(item)
                        }
                    },
                    modifier = Modifier.width(width).heightIn(max = height),
                )
            }
        }
    }
}
