package takagi.ru.monica.ui.password

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled

internal const val PasswordStackSpatialStiffness = 420f
internal const val PasswordStackSpringVisibilityThreshold = 0.001f

/**
 * Shared motion clocks on a single [Transition] so height, header morph, background stack cards
 * and toggle button stay locked in phase and reverse smoothly from their live position/velocity.
 *
 * - [spatialProgress]: critically damped (zero overshoot) for layout bounds, heights and button coordinates.
 * - [spinProgress]: subtly expressive M3E spring for the button's 360-degree turn and chevron morph.
 */
@Stable
internal data class PasswordStackMotion(
    private val animate: Boolean,
    private val targetExpanded: Boolean,
    private val spatialState: State<Float>,
    private val spinState: State<Float>,
) {
    fun spatialProgress(): Float =
        if (animate) spatialState.value else if (targetExpanded) 1f else 0f

    fun spinProgress(): Float =
        if (animate) spinState.value else if (targetExpanded) 1f else 0f
}

@Composable
internal fun Transition<Boolean>.rememberPasswordStackMotion(): PasswordStackMotion {
    val animate = LocalExpansionAnimationsEnabled.current
    val spatialState = animateFloat(
        transitionSpec = {
            if (animate) {
                spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = PasswordStackSpatialStiffness,
                    visibilityThreshold = PasswordStackSpringVisibilityThreshold,
                )
            } else {
                snap()
            }
        },
        label = "password_stack_spatial",
    ) { expanded ->
        if (expanded) 1f else 0f
    }
    val spinState = animateFloat(
        transitionSpec = {
            if (animate) {
                spring(
                    dampingRatio = 0.80f,
                    stiffness = PasswordStackSpatialStiffness,
                    visibilityThreshold = PasswordStackSpringVisibilityThreshold,
                )
            } else {
                snap()
            }
        },
        label = "password_stack_spin",
    ) { expanded ->
        if (expanded) 1f else 0f
    }
    return PasswordStackMotion(
        animate = animate,
        targetExpanded = targetState,
        spatialState = spatialState,
        spinState = spinState,
    )
}

/**
 * Persistent M3 Expressive toggle button: keeps one 48dp hit target across the entire expand/collapse
 * transition while rotating a full 360 degrees, shrinking from 36dp to a 30dp corner pill, morphing
 * its container from rounded-square to circle, and continuously reshaping the chevron down <-> up.
 *
 * All animation values are read in draw/graphicsLayer phases to avoid per-frame recomposition.
 */
@Composable
internal fun PasswordStackToggleButton(
    expanded: Boolean,
    motion: PasswordStackMotion,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val description = stringResource(if (expanded) R.string.collapse else R.string.expand)
    val containerColor = MaterialTheme.colorScheme.secondaryContainer
    val collapsedTint = MaterialTheme.colorScheme.onSurfaceVariant
    val expandedTint = MaterialTheme.colorScheme.onSecondaryContainer
    val dirSign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val chevron = remember { Path() }

    Box(
        modifier = modifier
            .size(48.dp)
            .testTag("password_stack_toggle")
            .clip(CircleShape)
            .then(if (enabled) Modifier.clickable(
                role = Role.Button,
                interactionSource = null,
                indication = ripple(bounded = true),
                onClick = onClick,
            )
            .semantics { contentDescription = description } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .size(36.dp)
                .graphicsLayer {
                    val spatial = motion.spatialProgress().coerceIn(0f, 1f)
                    val spin = motion.spinProgress()
                    // Full 360° expressive spin, mirrored in RTL so it rolls toward the trailing corner.
                    rotationZ = 360f * spin * dirSign
                    // Shrink smoothly from 36dp to 30dp visual diameter as it tucks into the corner.
                    val scale = lerpFloat(1f, 30f / 36f, spatial)
                    scaleX = scale
                    scaleY = scale
                }
        ) {
            val spatial = motion.spatialProgress().coerceIn(0f, 1f)
            val spin = motion.spinProgress().coerceIn(0f, 1f)

            // M3E tonal container bloom: rounded-square softens into a crisp circular pill.
            val containerAlpha = smoothstep(0.08f, 0.65f, spatial)
            if (containerAlpha > 0.001f) {
                val cornerFraction = lerpFloat(0.32f, 0.50f, spatial)
                val radius = size.minDimension * cornerFraction
                drawRoundRect(
                    color = containerColor.copy(alpha = containerColor.alpha * containerAlpha),
                    cornerRadius = CornerRadius(radius, radius),
                )
            }

            // Single chevron path keeps its recognizable V silhouette at the start/end of the turn
            // and glides cleanly through horizontal at mid-rotation (no dual-icon crossfade).
            val morph = smoothstep(0.16f, 0.84f, spin)
            val halfWidth = lerpFloat(5.75f, 5.25f, spatial).dp.toPx()
            val bend = halfWidth * 0.52f * (1f - 2f * morph)
            chevron.reset()
            chevron.moveTo(center.x - halfWidth, center.y - bend)
            chevron.lineTo(center.x, center.y + bend)
            chevron.lineTo(center.x + halfWidth, center.y - bend)
            drawPath(
                path = chevron,
                color = lerp(collapsedTint, expandedTint, spatial),
                style = Stroke(
                    width = lerpFloat(2.1f, 1.95f, spatial).dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }
    }
}

internal fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

internal fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}
