package takagi.ru.monica.bitwarden.ui

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import takagi.ru.monica.R
import takagi.ru.monica.ui.animation.HighRefreshDuringMotion

private const val VaultSpatialStiffness = 410f
private const val VaultExpressiveStiffness = 420f
private const val VaultExpressiveDamping = 0.78f
private const val VaultVisibilityThreshold = 0.001f

/**
 * Unified Material 3 Expressive motion clock for a Bitwarden vault card.
 *
 * Couples two springs on a single [MutableTransitionState] so every element reverses smoothly
 * from its live position and velocity from the same expanded state:
 * - [spatialProgress]: critically damped (no overshoot) for layout bounds, card height,
 *   corner radii, and persistent identity glide/scale.
 * - [expressiveProgress]: subtly cushioned M3E spring for geometric polygon morphing,
 *   medallion rotation, and the toggle button's 360-degree turn.
 */
@Stable
internal class BitwardenVaultMotion(
    private val enabled: Boolean,
    private val targetExpanded: Boolean,
    private val spatialState: State<Float>,
    private val expressiveState: State<Float>,
    private val visibility: MutableTransitionState<Boolean>,
) {
    fun spatialProgress(): Float =
        if (enabled) spatialState.value.coerceIn(0f, 1f) else if (targetExpanded) 1f else 0f

    fun expressiveProgress(): Float =
        if (enabled) expressiveState.value else if (targetExpanded) 1f else 0f

    fun progress(): Float = spatialProgress()

    val retainsBody: Boolean
        get() = if (enabled) visibility.currentState || visibility.targetState || !visibility.isIdle else targetExpanded
}

@Composable
internal fun rememberBitwardenVaultMotion(expanded: Boolean): BitwardenVaultMotion {
    val enabled = bitwardenMotionEnabled()
    // Replacing the transition when reduced motion changes snaps every property in lockstep.
    val visibility = remember(enabled) { MutableTransitionState(expanded) }
    visibility.targetState = expanded
    val transition = updateTransition(visibility, label = "bwVaultMotion")

    val spatial = transition.animateFloat(
        transitionSpec = {
            if (!enabled) {
                snap()
            } else {
                spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = VaultSpatialStiffness,
                    visibilityThreshold = VaultVisibilityThreshold,
                )
            }
        },
        label = "bwVaultSpatialProgress",
    ) { open -> if (open) 1f else 0f }

    val expressive = transition.animateFloat(
        transitionSpec = {
            if (!enabled) {
                snap()
            } else {
                spring(
                    dampingRatio = VaultExpressiveDamping,
                    stiffness = VaultExpressiveStiffness,
                    visibilityThreshold = VaultVisibilityThreshold,
                )
            }
        },
        label = "bwVaultExpressiveProgress",
    ) { open -> if (open) 1f else 0f }

    HighRefreshDuringMotion(enabled && !visibility.isIdle, enabled = enabled)
    return remember(enabled, expanded, spatial, expressive, visibility) {
        BitwardenVaultMotion(
            enabled = enabled,
            targetExpanded = expanded,
            spatialState = spatial,
            expressiveState = expressive,
            visibility = visibility,
        )
    }
}

/**
 * Persistent header choreography read exclusively in the draw/layer phase.
 *
 * Text is measured once at its full expanded typography and never duplicated or re-measured per
 * frame. When collapsed, the title rests at a compact scale slightly lower beside the medallion;
 * on expand, it glides upward and scales smoothly into its full editorial headline size, while
 * supporting lines follow in gentle harmonic waves.
 */
@Composable
internal fun Modifier.bitwardenIdentityMotion(
    motion: BitwardenVaultMotion,
    title: Boolean = false,
    depth: Int = 0,
): Modifier {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val dirSign = if (rtl) -1f else 1f
    return graphicsLayer {
        val remaining = 1f - motion.spatialProgress()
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
 * Staggered draw-phase entrance for expanded action groups and menu tiles.
 * Avoids recomposition while giving incoming controls a crisp M3E cascade as the card opens.
 */
@Composable
internal fun Modifier.bitwardenActionEntrance(
    motion: BitwardenVaultMotion,
    stage: Int = 0,
): Modifier {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return graphicsLayer {
        val p = motion.spatialProgress()
        val start = (0.08f + stage * 0.09f).coerceAtMost(0.42f)
        val end = (0.72f + stage * 0.11f).coerceAtMost(0.98f)
        val eased = vaultSmoothstep(start, end, p)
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
 * Persistent M3 Expressive expand/collapse toggle modeled after Monica's [PasswordStackToggleButton].
 *
 * Keeps a single 48dp accessible hit target across the entire transition while spinning 360°,
 * tucking from 36dp to 30dp, blooming a tonal rounded-square into a crisp circle, and morphing
 * one continuous chevron path between down and up without dual-icon crossfade ghosting.
 */
@Composable
internal fun BitwardenVaultToggleButton(
    expanded: Boolean,
    motion: BitwardenVaultMotion,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(if (expanded) R.string.collapse else R.string.expand)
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
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .size(36.dp)
                .graphicsLayer {
                    val spatial = motion.spatialProgress()
                    val spin = motion.expressiveProgress()
                    rotationZ = 360f * spin * dirSign
                    val scale = vaultLerpFloat(1f, 32f / 36f, spatial)
                    scaleX = scale
                    scaleY = scale
                },
        ) {
            val spatial = motion.spatialProgress()
            val spin = motion.expressiveProgress().coerceIn(0f, 1f)

            val containerBlend = vaultSmoothstep(0.04f, 0.72f, spatial)
            val cornerFraction = vaultLerpFloat(0.34f, 0.50f, spatial)
            val radius = size.minDimension * cornerFraction
            drawRoundRect(
                color = lerp(restContainer, expandedContainer, containerBlend),
                cornerRadius = CornerRadius(radius, radius),
            )

            val morph = vaultSmoothstep(0.16f, 0.84f, spin)
            val halfWidth = vaultLerpFloat(5.6f, 5.1f, spatial).dp.toPx()
            val bend = halfWidth * 0.52f * (1f - 2f * morph)
            chevron.reset()
            chevron.moveTo(center.x - halfWidth, center.y - bend)
            chevron.lineTo(center.x, center.y + bend)
            chevron.lineTo(center.x + halfWidth, center.y - bend)
            drawPath(
                path = chevron,
                color = lerp(collapsedTint, expandedTint, spatial),
                style = Stroke(
                    width = vaultLerpFloat(2.05f, 1.95f, spatial).dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }
    }
}

/**
 * Single measured height reveal sharing the header's critically damped spatial clock.
 *
 * Full-width body measurement remains cached across frames; following items in a [LazyColumn]
 * glide in exact pixel lockstep with the expanding card. Collapsed cards at rest keep zero
 * hidden action subtrees mounted, and lock-sensitive children disappear immediately on lock.
 */
@Composable
internal fun BitwardenExpandableSection(
    motion: BitwardenVaultMotion,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (!motion.retainsBody) return
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Layout(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds(),
        content = { Box(Modifier.fillMaxWidth()) { content() } },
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
                transformOrigin = TransformOrigin(if (rtl) 1f else 0f, 0f)
            }
        }
    }
}

internal fun vaultLerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

internal fun vaultSmoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}
