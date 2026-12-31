package takagi.ru.monica.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.window.SecureFlagPolicy
import kotlinx.coroutines.launch
import takagi.ru.monica.ui.animation.HighRefreshDuringMotion
import takagi.ru.monica.ui.haptic.rememberHapticFeedback
import takagi.ru.monica.utils.ScreenshotProtectionUtil
import takagi.ru.monica.utils.screenshotActivity

/**
 * Static action metadata for [TouchFieldMenu]. Never place passwords, TOTP seeds, or live codes
 * in [label]; resolve secrets inside [onClick] only at action time.
 */
@Immutable
internal data class FieldMenuAction(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val testTag: String? = null,
    val destructive: Boolean = false,
    val onClick: () -> Unit,
)

internal class TouchPressLocation {
    var coordinates: LayoutCoordinates? = null
    var point: IntOffset? = null

    fun resolveAnchor(): IntOffset? {
        val currentCoords = coordinates?.takeIf { it.isAttached } ?: return point
        return point ?: currentCoords.localToWindow(
            Offset(currentCoords.size.width / 2f, currentCoords.size.height / 2f),
        ).round()
    }
}

@Composable
internal fun rememberTouchPressLocation(): TouchPressLocation = remember { TouchPressLocation() }

/**
 * Observes pointer-down window coordinates in [PointerEventPass.Initial] without consuming events.
 * Existing click, long-click, ripple indication, scroll cancellation, keyboard, and accessibility
 * handling remain owned by foundation modifiers.
 */
internal fun Modifier.observeWindowTouchPoint(location: TouchPressLocation): Modifier =
    onGloballyPositioned { location.coordinates = it }
        .pointerInput(location) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val coordinates = location.coordinates
                location.point = coordinates?.takeIf { it.isAttached }
                    ?.localToWindow(down.position)
                    ?.round()
                try {
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                    } while (event.changes.any { it.pressed })
                    awaitPointerEvent(PointerEventPass.Final)
                } finally {
                    location.point = null
                }
            }
        }

/**
 * Shared touch-anchored trigger for password, account, custom field, and TOTP rows.
 */
@Composable
internal fun Modifier.touchFieldMenuTrigger(
    label: String,
    onOpen: (IntOffset) -> Unit,
    enabled: Boolean = true,
    allowLongPress: Boolean = false,
): Modifier {
    val location = rememberTouchPressLocation()
    val latestOpen by rememberUpdatedState(onOpen)
    val haptic = rememberHapticFeedback()

    val activate: () -> Unit = {
        val anchor = location.resolveAnchor()
        location.point = null
        if (anchor != null) {
            haptic.performLightClick()
            latestOpen(anchor)
        }
    }
    return observeWindowTouchPoint(location)
        .combinedClickable(
            enabled = enabled,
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
    val leading = if (layoutDirection == LayoutDirection.Ltr) {
        insetFromLeadingEdge
    } else {
        menu.width - insetFromLeadingEdge
    }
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

@Composable
internal fun rememberOverlaySecurePolicy(): SecureFlagPolicy {
    val context = LocalContext.current
    val forced = context.screenshotActivity()?.window?.let(ScreenshotProtectionUtil::hasForcedProtection) == true
    return if (forced) SecureFlagPolicy.SecureOn else SecureFlagPolicy.Inherit
}

/**
 * Compact shared Material 3 Expressive popup menu for password fields and TOTP cards.
 *
 * Uses one clean scrollable surface with subtle group dividers (no per-group tinted blocks or
 * icon badges), grows from the real touch point within safe drawing insets, respects reduced
 * motion and system animator settings, inherits/enforces window security, and dismisses
 * immediately on background pause or vault lock.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun TouchFieldMenu(
    anchor: IntOffset?,
    title: String,
    groups: List<List<FieldMenuAction>>,
    onDismiss: () -> Unit,
    popupTestTag: String = "password_field_action_popup",
) {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val configuration = LocalConfiguration.current
    val resources = LocalResources.current
    val haptic = rememberHapticFeedback()
    val window = LocalWindowInfo.current.containerSize
    val insets = WindowInsets.safeDrawing
    val margin = with(density) { 8.dp.roundToPx() }
    val gap = with(density) { 6.dp.roundToPx() }
    val leading = with(density) { 24.dp.roundToPx() }
    val left = insets.getLeft(density, direction) + margin
    val top = insets.getTop(density) + margin
    val right = insets.getRight(density, direction) + margin
    val bottom = insets.getBottom(density) + margin
    val windowWidth = window.width.takeIf { it > 0 }
        ?: with(density) { configuration.screenWidthDp.dp.roundToPx() }
    val windowHeight = window.height.takeIf { it > 0 }
        ?: with(density) { configuration.screenHeightDp.dp.roundToPx() }
    val preferredWidth = if (density.fontScale >= 1.5f) 260.dp else 236.dp
    val width = with(density) {
        (windowWidth - left - right).coerceAtLeast(1).toDp().coerceAtMost(preferredWidth)
    }
    val height = with(density) { (windowHeight - top - bottom).coerceAtLeast(1).toDp() }
    val latestDismiss by rememberUpdatedState(onDismiss)
    val anchorKey = anchor ?: IntOffset.Zero
    var accepted by remember(anchorKey) { mutableStateOf(false) }
    fun dismiss() {
        if (accepted) return
        accepted = true
        latestDismiss()
    }

    SecretLifecycleLockGuard(active = true, sessionKey = anchorKey, onClear = ::dismiss)

    val showMotion = localExpressiveMotionEnabled()
    val spatial = remember(anchorKey, showMotion) { Animatable(if (showMotion) 0f else 1f) }
    val opacity = remember(anchorKey, showMotion) { Animatable(if (showMotion) 0f else 1f) }
    val motion = remember { MotionScheme.expressive() }
    var origin by remember(anchorKey) { mutableStateOf(TransformOrigin.Center) }

    HighRefreshDuringMotion(
        active = showMotion && (spatial.isRunning || opacity.isRunning),
        enabled = showMotion,
    )

    val provider = remember(anchor, left, top, right, bottom, gap, leading) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize,
            ): IntOffset {
                val safe = IntRect(
                    left,
                    top,
                    (windowSize.width - right).coerceAtLeast(left),
                    (windowSize.height - bottom).coerceAtLeast(top),
                )
                val point = anchor ?: anchorBounds.center
                val placement = placeFieldMenu(point, safe, popupContentSize, layoutDirection, gap, leading)
                origin = placement.origin
                return placement.offset
            }
        }
    }

    LaunchedEffect(anchorKey, showMotion) {
        if (showMotion) {
            launch { spatial.animateTo(1f, motion.fastSpatialSpec()) }
            launch { opacity.animateTo(1f, motion.fastEffectsSpec()) }
        }
    }

    Popup(
        popupPositionProvider = provider,
        onDismissRequest = ::dismiss,
        properties = PopupProperties(
            focusable = true,
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            securePolicy = rememberOverlaySecurePolicy(),
        ),
    ) {
        CompositionLocalProvider(
            LocalDensity provides density,
            LocalLayoutDirection provides direction,
            LocalConfiguration provides configuration,
            LocalResources provides resources,
        ) {
            Box(
                modifier = Modifier
                    .width(width)
                    .heightIn(max = height)
                    .graphicsLayer {
                        val progress = spatial.value.coerceIn(0f, 1.035f)
                        scaleX = 0.9f + 0.1f * progress
                        scaleY = 0.79f + 0.21f * progress
                        alpha = opacity.value.coerceIn(0f, 1f)
                        transformOrigin = origin
                    }
                    .semantics {
                        testTagsAsResourceId = true
                        paneTitle = title
                    }
                    .testTag(popupTestTag),
            ) {
                FieldActionsMenuContent(
                    groups = groups,
                    onAction = { item ->
                        if (!accepted) {
                            haptic.performLightClick()
                            dismiss()
                            item.onClick()
                        }
                    },
                    modifier = Modifier
                        .width(width)
                        .heightIn(max = height),
                )
            }
        }
    }
}

/** One compact scrollable surface shared by password fields and TOTP cards. */
@Composable
internal fun FieldActionsMenuContent(
    groups: List<List<FieldMenuAction>>,
    onAction: (FieldMenuAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = colors.surfaceContainerHigh,
        contentColor = colors.onSurface,
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.32f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 4.dp),
        ) {
            groups.filter { it.isNotEmpty() }.forEachIndexed { index, actions ->
                if (index > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        color = colors.outlineVariant.copy(alpha = 0.55f),
                    )
                }
                actions.forEach { action ->
                    val itemModifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .let { base ->
                            if (action.testTag != null) base.testTag(action.testTag) else base
                        }
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = action.label,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    textDirection = TextDirection.ContentOrLtr,
                                ),
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = action.icon,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = if (action.destructive) colors.error else colors.onSurfaceVariant,
                            )
                        },
                        onClick = { onAction(action) },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp),
                        modifier = itemModifier,
                    )
                }
            }
        }
    }
}
