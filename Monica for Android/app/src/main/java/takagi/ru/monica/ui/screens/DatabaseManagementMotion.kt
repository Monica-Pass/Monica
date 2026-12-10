package takagi.ru.monica.ui.screens

import android.animation.ValueAnimator
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationEndReason
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LoadingIndicatorDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.material3.ripple
import androidx.compose.material3.toPath
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrain
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import takagi.ru.monica.R
import takagi.ru.monica.ui.LocalReduceAnimations
import takagi.ru.monica.ui.animation.HighRefreshDuringMotion
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.haptic.hapticClick
import takagi.ru.monica.ui.scale.LocalInterfaceScaleMoving

internal const val ManagementSpatialStiffness = 410f
internal const val ManagementExpressiveStiffness = 420f
internal const val ManagementExpressiveDamping = 0.78f
internal const val ManagementVisibilityThreshold = 0.001f

internal val DatabaseManagementGroupOuterRadius = 24.dp
internal val DatabaseManagementGroupInnerRadius = 6.dp
internal val DatabaseManagementPressedRadius = 14.dp

@Composable
internal fun rememberSystemAnimatorsEnabled(): Boolean {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var enabled by remember { mutableStateOf(ValueAnimator.areAnimatorsEnabled()) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START || event == Lifecycle.Event.ON_RESUME) {
                enabled = ValueAnimator.areAnimatorsEnabled()
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    return enabled
}

@Composable
internal fun rememberDatabaseManagementForeground(): Boolean {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var foreground by remember(lifecycle) {
        mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, _ ->
            foreground = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    return foreground
}

/**
 * Local spring permission for vault management cards, forms, and selectors.
 * Intentionally decoupled from [LocalReduceAnimations] (which `MainActivity` fixes to `true`
 * as a global shared-transition / lookahead guard), while strictly honoring the user's
 * in-app reduced-motion preference, OS animator scale, and live DPI-scale drag lock.
 */
@Composable
internal fun databaseManagementMotionEnabled(): Boolean =
    LocalExpansionAnimationsEnabled.current &&
        !LocalInterfaceScaleMoving.current &&
        rememberSystemAnimatorsEnabled()

/**
 * Page-level Material 3 Expressive backdrop color matching Bitwarden settings:
 * - Light mode uses `surfaceContainerLow` so crisp `surfaceContainerLowest` cards float cleanly.
 * - Dark mode uses `surface` so `surfaceContainerLow` cards stay calm and legible.
 */
@Composable
internal fun databaseManagementPageBackgroundColor(): Color {
    val scheme = MaterialTheme.colorScheme
    return if (scheme.surface.luminance() < 0.5f) {
        scheme.surface
    } else {
        scheme.surfaceContainerLow
    }
}

@Composable
internal fun databaseManagementScrolledBarColor(): Color {
    val scheme = MaterialTheme.colorScheme
    return if (scheme.surface.luminance() < 0.5f) {
        scheme.surfaceContainerLow
    } else {
        scheme.surfaceContainer
    }
}

@Composable
internal fun databaseManagementCardSurfaceColor(): Color {
    val scheme = MaterialTheme.colorScheme
    return if (scheme.surface.luminance() < 0.5f) {
        scheme.surfaceContainerLow
    } else {
        scheme.surfaceContainerLowest
    }
}

@Composable
internal fun databaseManagementInnerTileColor(): Color {
    val scheme = MaterialTheme.colorScheme
    return if (scheme.surface.luminance() < 0.5f) {
        lerp(scheme.surfaceContainer, scheme.surfaceContainerHigh, 0.45f)
    } else {
        scheme.surfaceContainerLow
    }
}

/**
 * Borderless Material 3 Expressive tonal surface ladder for cards that express
 * warning/conflict, default/emphasized, and expanded states through surface fill
 * rather than outer stroke borders.
 */
@Composable
internal fun databaseManagementTintedCardSurfaceColor(
    warning: Boolean = false,
    emphasized: Boolean = false,
    expanded: Boolean = false,
): Color {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    val base = databaseManagementCardSurfaceColor()
    return when {
        warning -> lerp(
            base,
            scheme.errorContainer,
            if (dark) {
                if (expanded) 0.30f else 0.22f
            } else {
                if (expanded) 0.34f else 0.24f
            },
        )
        emphasized -> lerp(
            base,
            scheme.primaryContainer,
            if (dark) {
                if (expanded) 0.26f else 0.18f
            } else {
                if (expanded) 0.24f else 0.16f
            },
        )
        expanded -> if (dark) {
            lerp(scheme.surfaceContainerLow, scheme.surfaceContainer, 0.85f)
        } else {
            lerp(base, scheme.primaryContainer, 0.08f)
        }
        else -> base
    }
}

/**
 * Matching nested tile surface for inner menu rows and secondary action buttons
 * placed inside a tinted or neutral expressive management card.
 */
@Composable
internal fun databaseManagementTintedInnerTileColor(
    warning: Boolean = false,
    emphasized: Boolean = false,
): Color {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    return when {
        warning -> if (dark) {
            lerp(scheme.surfaceContainer, scheme.errorContainer, 0.40f)
        } else {
            lerp(scheme.surfaceContainerLowest, scheme.errorContainer, 0.48f)
        }
        emphasized -> if (dark) {
            lerp(scheme.surfaceContainer, scheme.primaryContainer, 0.34f)
        } else {
            lerp(scheme.surfaceContainerLowest, scheme.primaryContainer, 0.36f)
        }
        else -> databaseManagementInnerTileColor()
    }
}

@Immutable
internal data class DatabaseManagementCornerRadii(
    val topStart: Dp,
    val topEnd: Dp,
    val bottomStart: Dp,
    val bottomEnd: Dp,
) {
    companion object {
        fun uniform(radius: Dp) = DatabaseManagementCornerRadii(radius, radius, radius, radius)

        fun vertical(
            first: Boolean = true,
            last: Boolean = true,
            outer: Dp = DatabaseManagementGroupOuterRadius,
            inner: Dp = DatabaseManagementGroupInnerRadius,
        ): DatabaseManagementCornerRadii {
            val top = if (first) outer else inner
            val bottom = if (last) outer else inner
            return DatabaseManagementCornerRadii(top, top, bottom, bottom)
        }

        fun horizontalConnected(
            first: Boolean = true,
            last: Boolean = true,
            outer: Dp = 24.dp,
            inner: Dp = 8.dp,
        ): DatabaseManagementCornerRadii {
            val start = if (first) outer else inner
            val end = if (last) outer else inner
            return DatabaseManagementCornerRadii(
                topStart = start,
                topEnd = end,
                bottomStart = start,
                bottomEnd = end,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun rememberDatabaseManagementInteractiveShape(
    radii: DatabaseManagementCornerRadii,
    pressed: Boolean = false,
    pressedRadius: Dp = DatabaseManagementPressedRadius,
): RoundedCornerShape {
    val motion = databaseManagementMotionEnabled()
    val targetTopStart = if (pressed) pressedRadius else radii.topStart
    val targetTopEnd = if (pressed) pressedRadius else radii.topEnd
    val targetBottomStart = if (pressed) pressedRadius else radii.bottomStart
    val targetBottomEnd = if (pressed) pressedRadius else radii.bottomEnd

    if (!motion) {
        return RoundedCornerShape(
            topStart = targetTopStart,
            topEnd = targetTopEnd,
            bottomEnd = targetBottomEnd,
            bottomStart = targetBottomStart,
        )
    }

    val spec = MaterialTheme.motionScheme.fastSpatialSpec<Dp>()
    val topStart by animateDpAsState(targetTopStart, spec, label = "dbMgmtTopStart")
    val topEnd by animateDpAsState(targetTopEnd, spec, label = "dbMgmtTopEnd")
    val bottomStart by animateDpAsState(targetBottomStart, spec, label = "dbMgmtBottomStart")
    val bottomEnd by animateDpAsState(targetBottomEnd, spec, label = "dbMgmtBottomEnd")
    HighRefreshDuringMotion(
        topStart != targetTopStart ||
            topEnd != targetTopEnd ||
            bottomStart != targetBottomStart ||
            bottomEnd != targetBottomEnd,
        enabled = motion,
    )

    return RoundedCornerShape(
        topStart = topStart.coerceAtLeast(0.dp),
        topEnd = topEnd.coerceAtLeast(0.dp),
        bottomEnd = bottomEnd.coerceAtLeast(0.dp),
        bottomStart = bottomStart.coerceAtLeast(0.dp),
    )
}

/**
 * Lookahead-aware spring size animation inspired by ImageToolbox's `animateContentSizeNoClip`.
 * Avoids harsh clipping of rounded surfaces and shadows while animating dynamic content changes.
 */
@Composable
internal fun Modifier.animateDatabaseContentSize(
    alignment: Alignment = Alignment.TopCenter,
    clipped: Boolean = false,
    animationSpec: FiniteAnimationSpec<IntSize> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = ManagementSpatialStiffness,
    ),
): Modifier {
    val motion = databaseManagementMotionEnabled() && !LocalReduceAnimations.current
    if (!motion) return this
    return this
        .then(if (clipped) Modifier.clipToBounds() else Modifier)
        .then(
            DatabaseSizeAnimationElement(
                animationSpec = animationSpec,
                alignment = alignment,
            )
        )
}

private data class DatabaseSizeAnimationElement(
    val animationSpec: FiniteAnimationSpec<IntSize>,
    val alignment: Alignment,
) : ModifierNodeElement<DatabaseSizeAnimationNode>() {
    override fun create(): DatabaseSizeAnimationNode = DatabaseSizeAnimationNode(
        animationSpec = animationSpec,
        alignment = alignment,
    )

    override fun update(node: DatabaseSizeAnimationNode) {
        node.animationSpec = animationSpec
        node.alignment = alignment
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "animateDatabaseContentSize"
        properties["animationSpec"] = animationSpec
        properties["alignment"] = alignment
    }
}

private val InvalidDatabaseIntSize = IntSize(Int.MIN_VALUE, Int.MIN_VALUE)

private class DatabaseSizeAnimationNode(
    var animationSpec: AnimationSpec<IntSize>,
    var alignment: Alignment,
) : LayoutModifierNode, Modifier.Node() {
    private var lookaheadSize: IntSize = InvalidDatabaseIntSize
    private var lookaheadConstraints: Constraints = Constraints()
        set(value) {
            field = value
            hasLookaheadConstraints = true
        }
    private var hasLookaheadConstraints = false

    private data class AnimData(val anim: Animatable<IntSize, AnimationVector2D>)
    private var animData: AnimData? by mutableStateOf(null)

    override fun onReset() {
        super.onReset()
        animData = null
    }

    override fun onAttach() {
        super.onAttach()
        lookaheadSize = InvalidDatabaseIntSize
        hasLookaheadConstraints = false
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int) =
        measurable.minIntrinsicWidth(height)

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int) =
        measurable.minIntrinsicHeight(width)

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int) =
        measurable.maxIntrinsicWidth(height)

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int) =
        measurable.maxIntrinsicHeight(width)

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val placeable = if (isLookingAhead) {
            lookaheadConstraints = constraints
            measurable.measure(constraints)
        } else {
            measurable.measure(if (hasLookaheadConstraints) lookaheadConstraints else constraints)
        }
        val measuredSize = IntSize(placeable.width, placeable.height)
        val (width, height) = if (isLookingAhead) {
            lookaheadSize = measuredSize
            measuredSize
        } else {
            val target = if (lookaheadSize != InvalidDatabaseIntSize) lookaheadSize else measuredSize
            constraints.constrain(animateTo(target))
        }
        return layout(width, height) {
            val offset = alignment.align(
                size = measuredSize,
                space = IntSize(width, height),
                layoutDirection = this@measure.layoutDirection,
            )
            placeable.place(offset)
        }
    }

    private fun animateTo(targetSize: IntSize): IntSize {
        val data = animData?.apply {
            val wasInterrupted = targetSize != anim.value && !anim.isRunning
            if (targetSize != anim.targetValue || wasInterrupted) {
                coroutineScope.launch {
                    val result = anim.animateTo(targetSize, animationSpec)
                    if (result.endReason == AnimationEndReason.Finished) {
                        // Settled cleanly.
                    }
                }
            }
        } ?: AnimData(Animatable(targetSize, IntSize.VectorConverter, IntSize(1, 1)))
        animData = data
        return data.anim.value
    }
}

/**
 * Unified Material 3 Expressive motion clock for expandable management panels and vault cards.
 *
 * Couples a critically damped spatial spring (container height, title glide, corner transitions)
 * with a softly cushioned expressive spring (polygon morphing, medallion rotation, chevron turn)
 * on one [MutableTransitionState] so interruptions reverse cleanly from live position and velocity.
 */
// A numeric frame sample for instrumentation; accessibility reads the control's action label.
internal val VaultMotionProgress = SemanticsPropertyKey<Float>("VaultMotionProgress")

@Stable
internal class DatabaseManagementExpansionMotion(
    internal val enabled: Boolean,
    internal val targetExpanded: Boolean,
    private val spatialState: State<Float>,
    private val expressiveState: State<Float>,
    private val visibility: MutableTransitionState<Boolean>,
) {
    fun spatialProgress(): Float =
        if (enabled) spatialState.value.coerceIn(0f, 1f) else if (targetExpanded) 1f else 0f

    fun expressiveProgress(): Float =
        if (enabled) expressiveState.value else if (targetExpanded) 1f else 0f

    val retainsBody: Boolean
        get() = if (enabled) visibility.currentState || visibility.targetState || !visibility.isIdle else targetExpanded

    val isMoving: Boolean
        get() = enabled && !visibility.isIdle

}

@Composable
internal fun rememberDatabaseManagementExpansionMotion(
    expanded: Boolean,
): DatabaseManagementExpansionMotion {
    val enabled = databaseManagementMotionEnabled()
    val visibility = remember(enabled) { MutableTransitionState(expanded) }
    visibility.targetState = expanded
    val transition = updateTransition(visibility, label = "dbMgmtExpansionMotion")

    val spatial = transition.animateFloat(
        transitionSpec = {
            if (!enabled) {
                snap()
            } else {
                spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = ManagementSpatialStiffness,
                    visibilityThreshold = ManagementVisibilityThreshold,
                )
            }
        },
        label = "dbMgmtSpatialProgress",
    ) { open -> if (open) 1f else 0f }

    val expressive = transition.animateFloat(
        transitionSpec = {
            if (!enabled) {
                snap()
            } else {
                spring(
                    dampingRatio = ManagementExpressiveDamping,
                    stiffness = ManagementExpressiveStiffness,
                    visibilityThreshold = ManagementVisibilityThreshold,
                )
            }
        },
        label = "dbMgmtExpressiveProgress",
    ) { open -> if (open) 1f else 0f }

    HighRefreshDuringMotion(enabled && !visibility.isIdle, enabled = enabled)
    return remember(enabled, expanded, spatial, expressive, visibility) {
        DatabaseManagementExpansionMotion(
            enabled = enabled,
            targetExpanded = expanded,
            spatialState = spatial,
            expressiveState = expressive,
            visibility = visibility,
        )
    }
}

/**
 * Persistent draw-phase header choreography modeled after Bitwarden's `bitwardenIdentityMotion`.
 * Text is measured once at full editorial scale and smoothly glides/scales in `graphicsLayer`.
 */
@Composable
internal fun Modifier.databaseManagementHeaderMotion(
    motion: DatabaseManagementExpansionMotion,
    title: Boolean = false,
    depth: Int = 0,
    editorial: Boolean = false,
): Modifier {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val dirSign = if (rtl) -1f else 1f
    return graphicsLayer {
        val remaining = 1f - motion.spatialProgress()
        val shrink = when {
            title && editorial -> 0.14f
            title -> 0.05f
            else -> (0.03f + 0.008f * depth).coerceAtMost(0.055f)
        }
        val scale = 1f - shrink * remaining
        scaleX = scale
        scaleY = scale
        transformOrigin = TransformOrigin(if (rtl) 1f else 0f, 0f)
        val xShiftDp = when {
            title && editorial -> 4.dp
            title -> 2.5.dp
            else -> (2.5f - 0.4f * depth).coerceAtLeast(1f).dp
        }
        val yShiftDp = when {
            title && editorial -> 6.dp
            title -> 2.dp
            else -> (3.5f + 1.2f * depth).dp
        }
        translationX = dirSign * xShiftDp.toPx() * remaining
        translationY = yShiftDp.toPx() * remaining
    }
}

@Composable
internal fun Modifier.databaseManagementStaggerEntrance(
    motion: DatabaseManagementExpansionMotion,
    stage: Int = 0,
): Modifier {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return graphicsLayer {
        val p = motion.spatialProgress()
        val start = (0.08f + stage * 0.09f).coerceAtMost(0.42f)
        val end = (0.72f + stage * 0.11f).coerceAtMost(0.98f)
        val eased = dbMgmtSmoothstep(start, end, p)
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
 * Single measured height reveal sharing the header's critically damped spatial spring so the
 * container, header, inner content, and following items in scroll containers glide in exact lockstep.
 *
 * When [interactive] is `false` (during collapse), pointer events and accessibility actions inside
 * the collapsing body are blocked immediately while the body smoothly finishes closing.
 */
@Composable
internal fun DatabaseManagementExpandableBody(
    motion: DatabaseManagementExpansionMotion,
    modifier: Modifier = Modifier,
    interactive: Boolean = motion.targetExpanded,
    fadeContent: Boolean = false,
    content: @Composable () -> Unit,
) {
    if (!motion.retainsBody) return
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
        val p = motion.spatialProgress()
        val height = constraints.constrainHeight((body.height * p).roundToInt())
        layout(constraints.constrainWidth(body.width), height) {
            body.placeRelativeWithLayer(0, (-12.dp.toPx() * (1f - p)).roundToInt()) {
                val scale = 0.97f + 0.03f * p
                scaleX = scale
                scaleY = scale
                if (fadeContent) {
                    alpha = dbMgmtSmoothstep(0.02f, 0.65f, p)
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
                transformOrigin = TransformOrigin(if (rtl) 1f else 0f, 0f)
            }
        }
    }
}

/**
 * Smooth conditional reveal for dynamic form cards and sub-options without jarring snaps or
 * double-animated height jumps. Respects reduced-motion and interface scaling states.
 */
@Composable
internal fun DatabaseManagementAnimatedReveal(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val motion = rememberDatabaseManagementExpansionMotion(visible)
    DatabaseManagementExpandableBody(
        motion = motion,
        modifier = modifier,
        interactive = visible,
        fadeContent = true,
        content = content,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private class DatabaseManagementMorphShape(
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
 * Official Material 3 Expressive [LoadingIndicator] that renders a static polygon under
 * reduced motion so accessibility preferences are honored cleanly.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DatabaseManagementExpressiveSpinner(
    color: Color,
    modifier: Modifier = Modifier,
) {
    val motion = databaseManagementMotionEnabled()
    val cleanModifier = modifier.clearAndSetSemantics {}
    if (motion) {
        LoadingIndicator(
            modifier = cleanModifier,
            color = color,
        )
    } else {
        LoadingIndicator(
            progress = { 0f },
            modifier = cleanModifier,
            color = color,
            polygons = LoadingIndicatorDefaults.IndeterminateIndicatorPolygons,
        )
    }
}

/**
 * Expressive M3E polygon medallion driven by an external progress lambda (zero per-frame recomposition).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DatabaseManagementMorphingMedallion(
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    fromPolygon: RoundedPolygon = MaterialShapes.Circle,
    toPolygon: RoundedPolygon = MaterialShapes.Cookie6Sided,
    progress: () -> Float = { 0f },
    busy: Boolean = false,
    size: Dp = 44.dp,
    iconSize: Dp = 21.dp,
) {
    val motion = databaseManagementMotionEnabled()
    val colorSpec = if (motion) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()
    val animatedContainer by animateColorAsState(containerColor, colorSpec, label = "dbMgmtMedallionBg")
    val animatedContent by animateColorAsState(contentColor, colorSpec, label = "dbMgmtMedallionFg")
    val morph = remember(fromPolygon, toPolygon) {
        if (fromPolygon === toPolygon) null else Morph(fromPolygon, toPolygon)
    }
    val staticShape = fromPolygon.toShape()
    val dirSign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                val raw = progress()
                val clamped = raw.coerceIn(0f, 1f)
                val scale = dbMgmtLerpFloat(0.92f, 1f, clamped)
                scaleX = scale
                scaleY = scale
                rotationZ = 16f * raw * dirSign
                shape = if (morph != null) DatabaseManagementMorphShape(morph, clamped) else staticShape
                clip = true
            }
            .background(animatedContainer),
        contentAlignment = Alignment.Center,
    ) {
        if (busy) {
            DatabaseManagementExpressiveSpinner(
                color = animatedContent,
                modifier = Modifier.size(iconSize + 5.dp),
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = animatedContent,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

/**
 * State-driven morphing polygon medallion that smoothly morphs whenever [targetPolygon] changes
 * (ideal for Tiga mode tiers, WebDAV connection states, and toggle rows).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DatabaseManagementStateMorphBadge(
    icon: ImageVector,
    targetPolygon: RoundedPolygon,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
) {
    val motion = databaseManagementMotionEnabled()
    val colorSpec = if (motion) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()
    val animatedBg by animateColorAsState(containerColor, colorSpec, label = "dbMgmtStateBadgeBg")
    val animatedFg by animateColorAsState(contentColor, colorSpec, label = "dbMgmtStateBadgeFg")
    var previousPolygon by remember { mutableStateOf(targetPolygon) }
    var activePolygon by remember { mutableStateOf(targetPolygon) }
    val progress = remember { Animatable(1f) }
    val dirSign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f

    LaunchedEffect(targetPolygon, motion) {
        if (targetPolygon !== activePolygon) {
            previousPolygon = activePolygon
            activePolygon = targetPolygon
            if (motion) {
                progress.snapTo(0f)
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = ManagementExpressiveDamping,
                        stiffness = ManagementExpressiveStiffness,
                    ),
                )
            } else {
                progress.snapTo(1f)
            }
        }
    }

    val morph = remember(previousPolygon, activePolygon) {
        if (previousPolygon === activePolygon) null else Morph(previousPolygon, activePolygon)
    }
    val staticShape = activePolygon.toShape()

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                val p = progress.value
                val clamped = p.coerceIn(0f, 1f)
                rotationZ = if (morph != null) 18f * (1f - p) * dirSign else 0f
                val pulse = 1f + 0.05f * (1f - kotlin.math.abs(2f * clamped - 1f))
                scaleX = if (morph != null) pulse else 1f
                scaleY = if (morph != null) pulse else 1f
                shape = if (morph != null && clamped < 0.999f) {
                    DatabaseManagementMorphShape(morph, clamped)
                } else {
                    staticShape
                }
                clip = true
            }
            .background(animatedBg),
        contentAlignment = Alignment.Center,
    ) {
        if (busy) {
            DatabaseManagementExpressiveSpinner(
                color = animatedFg,
                modifier = Modifier.size(iconSize + 4.dp),
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = animatedFg,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

/**
 * Persistent M3E expand/collapse chevron indicator rotating 360° with a single continuous path.
 */
@Composable
internal fun DatabaseManagementTogglePill(
    expanded: Boolean,
    motion: DatabaseManagementExpansionMotion,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val description = contentDescription ?: stringResource(if (expanded) R.string.collapse else R.string.expand)
    val restContainer = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f)
    val expandedContainer = MaterialTheme.colorScheme.secondaryContainer
    val collapsedTint = MaterialTheme.colorScheme.onSurfaceVariant
    val expandedTint = MaterialTheme.colorScheme.onSecondaryContainer
    val dirSign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val chevron = remember { Path() }

    val containerModifier = if (onClick != null) {
        modifier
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
                this.contentDescription = description
                this[VaultMotionProgress] = motion.spatialProgress()
            }
    } else {
        modifier
            .size(36.dp)
            .semantics { this.contentDescription = description }
    }

    Box(
        modifier = containerModifier,
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .size(36.dp)
                .graphicsLayer {
                    val spatial = motion.spatialProgress()
                    val spin = motion.expressiveProgress()
                    rotationZ = 360f * spin * dirSign
                    val scale = dbMgmtLerpFloat(1f, 32f / 36f, spatial)
                    scaleX = scale
                    scaleY = scale
                },
        ) {
            val spatial = motion.spatialProgress()
            val spin = motion.expressiveProgress().coerceIn(0f, 1f)

            val containerBlend = dbMgmtSmoothstep(0.04f, 0.72f, spatial)
            val cornerFraction = dbMgmtLerpFloat(0.34f, 0.50f, spatial)
            val radius = size.minDimension * cornerFraction
            drawRoundRect(
                color = lerp(restContainer, expandedContainer, containerBlend),
                cornerRadius = CornerRadius(radius, radius),
            )

            val morph = dbMgmtSmoothstep(0.16f, 0.84f, spin)
            val halfWidth = dbMgmtLerpFloat(5.6f, 5.1f, spatial).dp.toPx()
            val bend = halfWidth * 0.52f * (1f - 2f * morph)
            chevron.reset()
            chevron.moveTo(center.x - halfWidth, center.y - bend)
            chevron.lineTo(center.x, center.y + bend)
            chevron.lineTo(center.x + halfWidth, center.y - bend)
            drawPath(
                path = chevron,
                color = lerp(collapsedTint, expandedTint, spatial),
                style = Stroke(
                    width = dbMgmtLerpFloat(2.05f, 1.95f, spatial).dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }
    }
}

/**
 * Tactile circular M3 Expressive tonal icon button for TopAppBar back & utility actions.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DatabaseManagementTonalIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
    containerColor: Color = databaseManagementCardSurfaceColor(),
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    visualSize: Dp = 42.dp,
    iconSize: Dp = 20.dp,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val motion = databaseManagementMotionEnabled()
    val colorSpec = if (motion) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()
    val shape = rememberDatabaseManagementInteractiveShape(
        radii = DatabaseManagementCornerRadii.uniform(visualSize / 2),
        pressed = pressed && enabled,
        pressedRadius = 12.dp,
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.93f else 1f,
        animationSpec = if (motion) MaterialTheme.motionScheme.fastSpatialSpec() else snap(),
        label = "dbMgmtTonalIconScale",
    )
    val animatedContainer by animateColorAsState(
        targetValue = if (enabled) containerColor else MaterialTheme.colorScheme.surfaceContainerLow,
        animationSpec = colorSpec,
        label = "dbMgmtTonalIconBg",
    )
    val animatedContent by animateColorAsState(
        targetValue = if (enabled) contentColor else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
        animationSpec = colorSpec,
        label = "dbMgmtTonalIconFg",
    )

    Box(
        modifier = modifier
            .size(48.dp)
            .semantics(mergeDescendants = true) {
                this.contentDescription = contentDescription
            }
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClickLabel = contentDescription,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .size(visualSize)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
            shape = shape,
            color = animatedContainer,
            contentColor = animatedContent,
        ) {
            Box(
                modifier = Modifier
                    .size(visualSize)
                    .indication(
                        interactionSource = interactionSource,
                        indication = ripple(color = MaterialTheme.colorScheme.primary),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (busy) {
                    DatabaseManagementExpressiveSpinner(
                        color = animatedContent,
                        modifier = Modifier.size(iconSize + 2.dp),
                    )
                } else {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = animatedContent,
                        modifier = Modifier.size(iconSize),
                    )
                }
            }
        }
    }
}

/**
 * Connected Material 3 Expressive labeled capsule button matching Bitwarden's action group buttons:
 * spring corner morphing on press, subtle scale feedback, and official [LoadingIndicator].
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DatabaseManagementConnectedActionButton(
    label: String,
    icon: ImageVector?,
    radii: DatabaseManagementCornerRadii,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String = label,
    enabled: Boolean = true,
    busy: Boolean = false,
    minHeight: Dp = 48.dp,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    rippleColor: Color = MaterialTheme.colorScheme.primary,
    maxLines: Int = 2,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val motion = databaseManagementMotionEnabled()
    val shape = rememberDatabaseManagementInteractiveShape(
        radii = radii,
        pressed = pressed && enabled,
        pressedRadius = 12.dp,
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.96f else 1f,
        animationSpec = if (motion) MaterialTheme.motionScheme.fastSpatialSpec() else snap(),
        label = "dbMgmtConnectedActionScale",
    )
    val colorSpec = if (motion) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()
    val animatedBg by animateColorAsState(
        targetValue = if (enabled) containerColor else containerColor.copy(alpha = 0.45f),
        animationSpec = colorSpec,
        label = "dbMgmtConnectedActionBg",
    )
    val animatedFg by animateColorAsState(
        targetValue = if (enabled) contentColor else contentColor.copy(alpha = 0.38f),
        animationSpec = colorSpec,
        label = "dbMgmtConnectedActionFg",
    )

    Surface(
        modifier = modifier
            .heightIn(min = minHeight)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .semantics(mergeDescendants = true) {
                this.contentDescription = contentDescription
            }
            .clip(shape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(color = rippleColor),
                onClickLabel = contentDescription,
                onClick = onClick,
            ),
        shape = shape,
        color = animatedBg,
        contentColor = animatedFg,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (busy) {
                DatabaseManagementExpressiveSpinner(
                    color = animatedFg,
                    modifier = Modifier.size(19.dp),
                )
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = animatedFg,
                    modifier = Modifier.size(19.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = animatedFg,
                textAlign = TextAlign.Center,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Connected Material 3 Expressive icon button with spring corner morphing on press,
 * official [TooltipBox] long-press label discovery, and [DatabaseManagementExpressiveSpinner].
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DatabaseManagementConnectedIconButton(
    icon: ImageVector,
    contentDescription: String,
    radii: DatabaseManagementCornerRadii,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
    minHeight: Dp = 48.dp,
    containerColor: Color = databaseManagementInnerTileColor(),
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    rippleColor: Color = MaterialTheme.colorScheme.primary,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val motion = databaseManagementMotionEnabled()
    val shape = rememberDatabaseManagementInteractiveShape(
        radii = radii,
        pressed = pressed && enabled,
        pressedRadius = 12.dp,
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.94f else 1f,
        animationSpec = if (motion) MaterialTheme.motionScheme.fastSpatialSpec() else snap(),
        label = "dbMgmtConnectedIconScale",
    )
    val colorSpec = if (motion) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()
    val animatedBg by animateColorAsState(
        targetValue = if (enabled) containerColor else containerColor.copy(alpha = 0.45f),
        animationSpec = colorSpec,
        label = "dbMgmtConnectedIconBg",
    )
    val animatedFg by animateColorAsState(
        targetValue = if (enabled) contentColor else contentColor.copy(alpha = 0.38f),
        animationSpec = colorSpec,
        label = "dbMgmtConnectedIconFg",
    )

    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(
            TooltipAnchorPosition.Above,
        ),
        tooltip = {
            PlainTooltip {
                Text(contentDescription)
            }
        },
        state = rememberTooltipState(),
        enableUserInput = enabled,
    ) {
        Surface(
            modifier = modifier
                .heightIn(min = minHeight)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .semantics(mergeDescendants = true) {
                    this.contentDescription = contentDescription
                }
                .clip(shape)
                .clickable(
                    enabled = enabled,
                    role = Role.Button,
                    interactionSource = interactionSource,
                    indication = ripple(color = rippleColor),
                    onClickLabel = contentDescription,
                    onClick = onClick,
                ),
            shape = shape,
            color = animatedBg,
            contentColor = animatedFg,
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (busy) {
                    DatabaseManagementExpressiveSpinner(
                        color = animatedFg,
                        modifier = Modifier.size(21.dp),
                    )
                } else {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = animatedFg,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

/**
 * Tactile bottom-trailing Material 3 Expressive FAB with spring corner morphing on press,
 * matching `BitwardenAddVaultFab`.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DatabaseManagementExpressiveFab(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val motion = databaseManagementMotionEnabled()
    val shape = rememberDatabaseManagementInteractiveShape(
        radii = DatabaseManagementCornerRadii.uniform(18.dp),
        pressed = pressed,
        pressedRadius = 12.dp,
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = if (motion) MaterialTheme.motionScheme.fastSpatialSpec() else snap(),
        label = "dbMgmtFabScale",
    )

    FloatingActionButton(
        onClick = hapticClick(onClick),
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
        shape = shape,
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        interactionSource = interactionSource,
        elevation = FloatingActionButtonDefaults.elevation(
            defaultElevation = 3.dp,
            pressedElevation = 6.dp,
        ),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(26.dp),
        )
    }
}

internal fun dbMgmtLerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

internal fun dbMgmtSmoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}
