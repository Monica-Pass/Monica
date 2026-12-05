package takagi.ru.monica.autofill_ng.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.toPath
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import takagi.ru.monica.ui.animation.AnimationUtils
import takagi.ru.monica.ui.animation.HighRefreshDuringMotion
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import kotlin.math.abs

internal val AutofillOuterRadius = 20.dp
internal val AutofillCardRadius = 18.dp
internal val AutofillInnerRadius = 6.dp
internal val AutofillPressedRadius = 10.dp

@Immutable
internal data class AutofillCornerRadii(
    val topStart: Dp,
    val topEnd: Dp,
    val bottomStart: Dp,
    val bottomEnd: Dp,
) {
    fun toShape(): RoundedCornerShape = RoundedCornerShape(
        topStart = topStart,
        topEnd = topEnd,
        bottomEnd = bottomEnd,
        bottomStart = bottomStart,
    )

    companion object {
        fun uniform(radius: Dp) = AutofillCornerRadii(radius, radius, radius, radius)

        fun vertical(
            index: Int,
            count: Int,
            outer: Dp = AutofillOuterRadius,
            inner: Dp = AutofillInnerRadius,
        ): AutofillCornerRadii {
            val top = if (count <= 1 || index <= 0) outer else inner
            val bottom = if (count <= 1 || index >= count - 1) outer else inner
            return AutofillCornerRadii(
                topStart = top,
                topEnd = top,
                bottomStart = bottom,
                bottomEnd = bottom,
            )
        }

        fun topCap(
            outer: Dp = AutofillCardRadius,
            inner: Dp = AutofillInnerRadius,
        ) = AutofillCornerRadii(outer, outer, inner, inner)

        fun bottomCap(
            outer: Dp = AutofillCardRadius,
            inner: Dp = AutofillInnerRadius,
        ) = AutofillCornerRadii(inner, inner, outer, outer)
    }
}

@Composable
internal fun autofillMotionEnabled(): Boolean = LocalExpansionAnimationsEnabled.current

/**
 * Spring-animated M3 Expressive corner shape that responds to press/state changes and snaps
 * immediately when reduced motion is active via [LocalExpansionAnimationsEnabled].
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun rememberAutofillInteractiveShape(
    radii: AutofillCornerRadii,
    pressed: Boolean = false,
    pressedRadius: Dp = AutofillPressedRadius,
): RoundedCornerShape {
    val motion = autofillMotionEnabled()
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
    val topStart by animateDpAsState(targetTopStart, spec, label = "autofillTopStart")
    val topEnd by animateDpAsState(targetTopEnd, spec, label = "autofillTopEnd")
    val bottomStart by animateDpAsState(targetBottomStart, spec, label = "autofillBottomStart")
    val bottomEnd by animateDpAsState(targetBottomEnd, spec, label = "autofillBottomEnd")
    val animating = topStart != targetTopStart || topEnd != targetTopEnd ||
        bottomStart != targetBottomStart || bottomEnd != targetBottomEnd
    HighRefreshDuringMotion(active = animating, enabled = motion)

    return RoundedCornerShape(
        topStart = topStart.coerceAtLeast(0.dp),
        topEnd = topEnd.coerceAtLeast(0.dp),
        bottomEnd = bottomEnd.coerceAtLeast(0.dp),
        bottomStart = bottomStart.coerceAtLeast(0.dp),
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun animateAutofillColor(
    targetValue: Color,
    label: String,
): Color {
    val motion = autofillMotionEnabled()
    val color by animateColorAsState(
        targetValue = targetValue,
        animationSpec = if (motion) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap(),
        label = label,
    )
    return color
}

internal fun autofillExpansionEnter(animate: Boolean): EnterTransition = if (animate) {
    expandVertically(
        animationSpec = AnimationUtils.expansionSizeSpec,
        expandFrom = Alignment.Top,
    ) + fadeIn(
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
    )
} else {
    EnterTransition.None
}

internal fun autofillExpansionExit(animate: Boolean): ExitTransition = if (animate) {
    shrinkVertically(
        animationSpec = AnimationUtils.expansionSizeSpec,
        shrinkTowards = Alignment.Top,
    ) + fadeOut(
        animationSpec = tween(durationMillis = 110, easing = FastOutLinearInEasing),
    )
} else {
    ExitTransition.None
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private class AutofillMorphShape(
    private val morph: Morph,
    private val progress: Float,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = morph.toPath(progress.coerceIn(0f, 1f))
        val scale = minOf(size.width, size.height)
        path.transform(Matrix().apply { scale(scale, scale) })
        path.translate(size.center - path.getBounds().center)
        return Outline.Generic(path)
    }
}

/**
 * Spring-animated M3 Expressive [MaterialShapes] polygon morph between two shapes.
 * Snaps immediately when reduced motion is active via [LocalExpansionAnimationsEnabled].
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun rememberAutofillPolygonShape(
    from: RoundedPolygon,
    to: RoundedPolygon = from,
    morphed: Boolean = false,
    fast: Boolean = true,
): Shape {
    if (from === to) return from.toShape()
    val motion = autofillMotionEnabled()
    if (!motion) {
        val resolved = if (morphed) to else from
        return resolved.toShape()
    }

    val morph = remember(from, to) { Morph(from, to) }
    val target = if (morphed) 1f else 0f
    val spec = if (fast) {
        MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    } else {
        MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    }
    val progress by animateFloatAsState(
        targetValue = target,
        animationSpec = spec,
        label = "autofillPolygonMorph",
    )
    HighRefreshDuringMotion(active = abs(progress - target) > 0.001f, enabled = motion)
    return remember(morph, progress) { AutofillMorphShape(morph, progress) }
}

/**
 * Spring-animated M3 Expressive polygon morph for multi-state transitions (e.g. switching storage
 * source filters). Snaps immediately when reduced motion is active.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun rememberAutofillTransitionPolygonShape(
    target: RoundedPolygon,
    fast: Boolean = false,
): Shape {
    val motion = autofillMotionEnabled()
    var fromPolygon by remember { mutableStateOf(target) }
    var toPolygon by remember { mutableStateOf(target) }
    val progress = remember { Animatable(1f) }
    val spec = if (fast) {
        MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    } else {
        MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    }

    LaunchedEffect(target, motion) {
        if (!motion) {
            fromPolygon = target
            toPolygon = target
            progress.snapTo(1f)
        } else if (target !== toPolygon) {
            fromPolygon = toPolygon
            toPolygon = target
            progress.snapTo(0f)
            progress.animateTo(1f, animationSpec = spec)
        }
    }

    val isMorphing = motion && fromPolygon !== toPolygon
    HighRefreshDuringMotion(active = isMorphing && progress.isRunning, enabled = motion)
    if (!isMorphing) {
        return target.toShape()
    }
    val morph = remember(fromPolygon, toPolygon) { Morph(fromPolygon, toPolygon) }
    val currentProgress = progress.value
    return remember(morph, currentProgress) { AutofillMorphShape(morph, currentProgress) }
}

/**
 * Compact borderless M3 Expressive polygon icon badge with tonal color transitions and optional
 * spring morphing.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AutofillPolygonBadge(
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    polygon: RoundedPolygon = MaterialShapes.Clover4Leaf,
    morphedPolygon: RoundedPolygon = polygon,
    morphed: Boolean = false,
    fast: Boolean = true,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    contentDescription: String? = null,
) {
    val animatedContainer = animateAutofillColor(containerColor, label = "autofillBadgeContainer")
    val animatedContent = animateAutofillColor(contentColor, label = "autofillBadgeContent")
    val shape = rememberAutofillPolygonShape(
        from = polygon,
        to = morphedPolygon,
        morphed = morphed,
        fast = fast,
    )

    Surface(
        modifier = modifier.size(size),
        shape = shape,
        color = animatedContainer,
        contentColor = animatedContent,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = animatedContent,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}
