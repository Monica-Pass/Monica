package design.monica.details.expansion

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.material3.toPath
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import design.monica.details.motion.MotionCornerRadii
import java.util.Locale
import kotlin.math.roundToInt

// Exact BitwardenVaultMotion spring constants at 1.0x speed.
internal const val DB_CARD_SPATIAL_STIFFNESS = 410f
internal const val DB_CARD_EXPRESSIVE_STIFFNESS = 420f
internal const val DB_CARD_EXPRESSIVE_DAMPING = 0.78f
internal const val DB_CARD_VISIBILITY_THRESHOLD = 0.001f
private const val DB_CARD_FAST_SPATIAL_STIFFNESS = 1400f
private const val DB_CARD_FAST_EFFECTS_STIFFNESS = 3800f

/**
 * Unified Material 3 Expressive expansion clock ported directly from `BitwardenVaultMotion.kt`.
 *
 * Always instantiate unconditionally at card composition (starting collapsed), never inside
 * `if (expanded)`, so the first tap animates continuously from 0 -> 1 and mid-flight taps reverse
 * seamlessly from live position and velocity.
 *
 * - [spatialProgress]: critically damped (`dampingRatio = 1.0f`, `stiffness = 410f` at 1x)
 *   for measured body height, below-card push, corner radius, header identity glide/scale,
 *   and staggered action entrance.
 * - [expressiveProgress]: subtly cushioned M3E spring (`dampingRatio = 0.78f`, `stiffness = 420f` at 1x)
 *   for [MaterialShapes] polygon morphing, medallion turn, and the 360° toggle chevron spin.
 */
@Stable
internal class DatabaseCardExpansionClock(
    val enabled: Boolean,
    val targetExpanded: Boolean,
    val timeScale: Float,
    private val spatialState: State<Float>,
    private val expressiveState: State<Float>,
    private val visibility: MutableTransitionState<Boolean>,
) {
    fun spatialProgress(): Float =
        if (enabled) spatialState.value.coerceIn(0f, 1f) else if (targetExpanded) 1f else 0f

    fun expressiveProgress(): Float =
        if (enabled) expressiveState.value else if (targetExpanded) 1f else 0f

    val retainsBody: Boolean
        get() = if (enabled) {
            visibility.currentState || visibility.targetState || !visibility.isIdle
        } else {
            targetExpanded
        }

    val isMoving: Boolean
        get() = enabled && !visibility.isIdle

    fun progressStateDescription(): String =
        String.format(Locale.US, "%.3f", spatialProgress())
}

@Composable
internal fun rememberDatabaseCardExpansionClock(
    expanded: Boolean,
    motionEnabled: Boolean,
    timeScale: Float = 1f,
): DatabaseCardExpansionClock {
    val safeScale = if (motionEnabled && timeScale > 0f) timeScale else 1f
    val stiffnessDivisor = safeScale * safeScale

    // Replacing the transition state when reduced-motion toggles snaps every property in lockstep.
    val visibility = remember(motionEnabled) { MutableTransitionState(expanded) }
    visibility.targetState = expanded
    val transition = updateTransition(visibility, label = "dbCardExpansionMotion")

    val spatial = transition.animateFloat(
        transitionSpec = {
            if (!motionEnabled) {
                snap()
            } else {
                spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = DB_CARD_SPATIAL_STIFFNESS / stiffnessDivisor,
                    visibilityThreshold = DB_CARD_VISIBILITY_THRESHOLD,
                )
            }
        },
        label = "dbCardSpatialProgress",
    ) { open -> if (open) 1f else 0f }

    val expressive = transition.animateFloat(
        transitionSpec = {
            if (!motionEnabled) {
                snap()
            } else {
                spring(
                    dampingRatio = DB_CARD_EXPRESSIVE_DAMPING,
                    stiffness = DB_CARD_EXPRESSIVE_STIFFNESS / stiffnessDivisor,
                    visibilityThreshold = DB_CARD_VISIBILITY_THRESHOLD,
                )
            }
        },
        label = "dbCardExpressiveProgress",
    ) { open -> if (open) 1f else 0f }

    return remember(motionEnabled, expanded, safeScale, spatial, expressive, visibility) {
        DatabaseCardExpansionClock(
            enabled = motionEnabled,
            targetExpanded = expanded,
            timeScale = safeScale,
            spatialState = spatial,
            expressiveState = expressive,
            visibility = visibility,
        )
    }
}

/**
 * Persistent header choreography read exclusively in `graphicsLayer` (zero per-frame text
 * re-measurement), matching `BitwardenVaultMotion.bitwardenIdentityMotion`.
 */
@Composable
internal fun Modifier.databaseCardIdentityMotion(
    clock: DatabaseCardExpansionClock,
    title: Boolean = false,
    depth: Int = 0,
): Modifier {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val dirSign = if (rtl) -1f else 1f
    return graphicsLayer {
        val remaining = 1f - clock.spatialProgress()
        val shrink = if (title) 0.14f else (0.03f + 0.008f * depth).coerceAtMost(0.055f)
        val scale = 1f - shrink * remaining
        scaleX = scale
        scaleY = scale
        transformOrigin = TransformOrigin(if (rtl) 1f else 0f, 0f)
        val xShiftDp = if (title) 4.dp else (2.5f - 0.4f * depth).coerceAtLeast(1f).dp
        val yShiftDp = if (title) 6.dp else (3.5f + 1.2f * depth).dp
        translationX = dirSign * xShiftDp.toPx() * remaining
        translationY = yShiftDp.toPx() * remaining
    }
}

/**
 * Staggered draw-phase entrance for expanded action bar and inner grouped rows,
 * matching `BitwardenVaultMotion.bitwardenActionEntrance`.
 */
@Composable
internal fun Modifier.databaseCardActionEntrance(
    clock: DatabaseCardExpansionClock,
    stage: Int = 0,
): Modifier {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return graphicsLayer {
        val p = clock.spatialProgress()
        val start = (0.08f + stage * 0.09f).coerceAtMost(0.42f)
        val end = (0.72f + stage * 0.11f).coerceAtMost(0.98f)
        val eased = dbCardSmoothstep(start, end, p)
        alpha = eased
        val scale = 0.94f + 0.06f * eased
        scaleX = scale
        scaleY = scale
        transformOrigin = TransformOrigin(if (rtl) 1f else 0f, 0f)
        translationY = -10.dp.toPx() * (1f - eased)
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }
}

/**
 * Single measured height reveal sharing the header's critically damped spatial clock,
 * matching `BitwardenVaultMotion.BitwardenExpandableSection`.
 *
 * Keeps the outer container un-nested (no outer `animateContentSize`, no Lazy `animateItem`)
 * so cards below glide in exact pixel lockstep with the expanding card. When [interactive] is
 * false (mid-collapse), child controls are pointer-blocked and removed from accessibility actions
 * while the shrinking visual frame remains observable until collapse settles and unmounts.
 */
@Composable
internal fun DatabaseCardExpandableBody(
    clock: DatabaseCardExpansionClock,
    interactive: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (!clock.retainsBody) return
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val bodyModifier = if (interactive) {
        Modifier.fillMaxWidth()
    } else {
        Modifier
            .fillMaxWidth()
            .clearAndSetSemantics {}
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.forEach { it.consume() }
                    }
                }
            }
    }

    Layout(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds(),
        content = { Box(bodyModifier) { content() } },
    ) { measurables, constraints ->
        val body = measurables.single().measure(
            constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity),
        )
        val p = clock.spatialProgress()
        val height = constraints.constrainHeight((body.height * p).roundToInt())
        layout(constraints.constrainWidth(body.width), height) {
            body.placeRelativeWithLayer(0, (-12.dp.toPx() * (1f - p)).roundToInt()) {
                val scale = 0.97f + 0.03f * p
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(if (rtl) 1f else 0f, 0f)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private class DatabaseCardMorphShape(
    private val morph: Morph,
    private val progress: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val path = morph.toPath(progress.coerceIn(0f, 1f))
        val scale = minOf(size.width, size.height)
        path.transform(Matrix().apply { scale(scale, scale) })
        path.translate(size.center - path.getBounds().center)
        return Outline.Generic(path)
    }
}

/**
 * Geometric Material 3 Expressive medallion driven by [MaterialShapes] + [Morph],
 * matching `BitwardenSettingsComponents.BitwardenMorphingMedallion`.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DatabaseCardMorphingMedallion(
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    clock: DatabaseCardExpansionClock,
    modifier: Modifier = Modifier,
    fromPolygon: RoundedPolygon = MaterialShapes.Circle,
    toPolygon: RoundedPolygon = MaterialShapes.Cookie6Sided,
    size: Dp = 44.dp,
    iconSize: Dp = 21.dp,
) {
    val colorSpec = scaledEffectsColorSpec(clock.enabled, clock.timeScale)
    val animatedContainer by animateColorAsState(containerColor, colorSpec, label = "dbCardMedallionBg")
    val animatedContent by animateColorAsState(contentColor, colorSpec, label = "dbCardMedallionFg")
    val morph = remember(fromPolygon, toPolygon) {
        if (fromPolygon === toPolygon) null else Morph(fromPolygon, toPolygon)
    }
    val staticShape = fromPolygon.toShape()
    val dirSign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                val raw = clock.expressiveProgress()
                val clamped = raw.coerceIn(0f, 1f)
                val scale = dbCardLerp(0.92f, 1f, clamped)
                scaleX = scale
                scaleY = scale
                rotationZ = 16f * raw * dirSign
                shape = if (morph != null) DatabaseCardMorphShape(morph, clamped) else staticShape
                clip = true
            }
            .background(animatedContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = animatedContent,
            modifier = Modifier.size(iconSize),
        )
    }
}

/**
 * Persistent M3 Expressive expand/collapse button with 48dp hit target, 360° expressive spin,
 * container radius/color bloom, and single continuous chevron path morph — exact match to
 * `BitwardenVaultMotion.BitwardenVaultToggleButton`.
 */
@Composable
internal fun DatabaseCardToggleButton(
    expanded: Boolean,
    clock: DatabaseCardExpansionClock,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val description = if (expanded) "收起" else "展开"
    val restContainer = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f)
    val expandedContainer = MaterialTheme.colorScheme.secondaryContainer
    val collapsedTint = MaterialTheme.colorScheme.onSurfaceVariant
    val expandedTint = MaterialTheme.colorScheme.onSecondaryContainer
    val dirSign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val chevron = remember { Path() }

    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                role = Role.Button,
                interactionSource = null,
                indication = ripple(bounded = true, color = MaterialTheme.colorScheme.primary),
                onClickLabel = description,
                onClick = onClick,
            )
            .semantics {
                contentDescription = description
                stateDescription = clock.progressStateDescription()
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .size(36.dp)
                .graphicsLayer {
                    val spatial = clock.spatialProgress()
                    val spin = clock.expressiveProgress()
                    rotationZ = 360f * spin * dirSign
                    val scale = dbCardLerp(1f, 32f / 36f, spatial)
                    scaleX = scale
                    scaleY = scale
                },
        ) {
            val spatial = clock.spatialProgress()
            val spin = clock.expressiveProgress().coerceIn(0f, 1f)

            val containerBlend = dbCardSmoothstep(0.04f, 0.72f, spatial)
            val cornerFraction = dbCardLerp(0.34f, 0.50f, spatial)
            val radius = size.minDimension * cornerFraction
            drawRoundRect(
                color = lerp(restContainer, expandedContainer, containerBlend),
                cornerRadius = CornerRadius(radius, radius),
            )

            val morph = dbCardSmoothstep(0.16f, 0.84f, spin)
            val halfWidth = dbCardLerp(5.6f, 5.1f, spatial).dp.toPx()
            val bend = halfWidth * 0.52f * (1f - 2f * morph)
            chevron.reset()
            chevron.moveTo(center.x - halfWidth, center.y - bend)
            chevron.lineTo(center.x, center.y + bend)
            chevron.lineTo(center.x + halfWidth, center.y - bend)
            drawPath(
                path = chevron,
                color = lerp(collapsedTint, expandedTint, spatial),
                style = Stroke(
                    width = dbCardLerp(2.05f, 1.95f, spatial).dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }
    }
}

@Composable
internal fun rememberScaledInteractiveShape(
    radii: MotionCornerRadii,
    pressed: Boolean,
    motionEnabled: Boolean,
    timeScale: Float = 1f,
    pressedRadius: Dp = 14.dp,
    spatialStiffness: Float = DB_CARD_FAST_SPATIAL_STIFFNESS,
): RoundedCornerShape {
    val targetTopStart = if (pressed) pressedRadius else radii.topStart
    val targetTopEnd = if (pressed) pressedRadius else radii.topEnd
    val targetBottomStart = if (pressed) pressedRadius else radii.bottomStart
    val targetBottomEnd = if (pressed) pressedRadius else radii.bottomEnd

    if (!motionEnabled) {
        return RoundedCornerShape(
            topStart = targetTopStart,
            topEnd = targetTopEnd,
            bottomEnd = targetBottomEnd,
            bottomStart = targetBottomStart,
        )
    }

    val safeScale = if (timeScale > 0f) timeScale else 1f
    val spec = spring<Dp>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = spatialStiffness / (safeScale * safeScale),
    )
    val topStart by animateDpAsState(targetTopStart, spec, label = "dbCardTopStart")
    val topEnd by animateDpAsState(targetTopEnd, spec, label = "dbCardTopEnd")
    val bottomStart by animateDpAsState(targetBottomStart, spec, label = "dbCardBottomStart")
    val bottomEnd by animateDpAsState(targetBottomEnd, spec, label = "dbCardBottomEnd")

    return RoundedCornerShape(
        topStart = topStart.coerceAtLeast(0.dp),
        topEnd = topEnd.coerceAtLeast(0.dp),
        bottomEnd = bottomEnd.coerceAtLeast(0.dp),
        bottomStart = bottomStart.coerceAtLeast(0.dp),
    )
}

internal fun scaledEffectsColorSpec(motionEnabled: Boolean, timeScale: Float = 1f): AnimationSpec<Color> {
    if (!motionEnabled) return snap()
    val safeScale = if (timeScale > 0f) timeScale else 1f
    return spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = DB_CARD_FAST_EFFECTS_STIFFNESS / (safeScale * safeScale),
    )
}

internal fun dbCardLerp(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

internal fun dbCardSmoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}
