package design.monica.details.motion

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

// ============================================================================
// Motion Physics — Material 3 Expressive Critically-Damped Spatial Springs
// ============================================================================

private const val RISING_ENTER_STIFFNESS = 380f
private const val RISING_RETURN_STIFFNESS = 460f
private const val AXIS_ENTER_STIFFNESS = 420f
private const val AXIS_RETURN_STIFFNESS = 500f
private const val PAGE_VISIBILITY_THRESHOLD = 0.001f

fun createMotionEnabled(reduceMotionOverride: Boolean): Boolean =
    !reduceMotionOverride && ValueAnimator.areAnimatorsEnabled()

internal fun CreateMotionVariant.springSpec(entering: Boolean): SpringSpec<Float> = when (this) {
    CreateMotionVariant.RISING_SHEET -> spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = if (entering) RISING_ENTER_STIFFNESS else RISING_RETURN_STIFFNESS,
        visibilityThreshold = PAGE_VISIBILITY_THRESHOLD,
    )
    CreateMotionVariant.SHARED_AXIS -> spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = if (entering) AXIS_ENTER_STIFFNESS else AXIS_RETURN_STIFFNESS,
        visibilityThreshold = PAGE_VISIBILITY_THRESHOLD,
    )
}

/**
 * Draw-phase entrance choreography scope passed to the incoming Create form.
 * Reads animation progress exclusively inside [graphicsLayer] to avoid per-frame recomposition
 * and prevent double-layered text overlap with the receding database list.
 */
@Stable
class CreateMotionScope internal constructor(
    private val variant: CreateMotionVariant,
    private val motionEnabled: Boolean,
    private val progressProvider: () -> Float,
) {
    @Composable
    fun Modifier.createFormSectionEntrance(stage: Int): Modifier {
        if (!motionEnabled) return this
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val dirSign = if (rtl) -1f else 1f
        return graphicsLayer {
            val p = progressProvider().coerceIn(0f, 1f)
            if (p >= 0.999f) return@graphicsLayer
            when (variant) {
                CreateMotionVariant.RISING_SHEET -> {
                    val start = (0.14f + stage * 0.04f).coerceAtMost(0.32f)
                    val end = (0.64f + stage * 0.06f).coerceAtMost(0.92f)
                    val eased = motionSmoothstep(start, end, p)
                    alpha = eased
                    val shiftDp = if (stage == 0) 6.dp else (10 + stage * 3).dp
                    translationY = shiftDp.toPx() * (1f - eased)
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
                CreateMotionVariant.SHARED_AXIS -> {
                    val start = (0.24f + stage * 0.03f).coerceAtMost(0.38f)
                    val end = (0.72f + stage * 0.05f).coerceAtMost(0.94f)
                    val eased = motionSmoothstep(start, end, p)
                    alpha = eased
                    val shiftDp = if (stage == 0) 10.dp else (14 + stage * 2).dp
                    translationX = shiftDp.toPx() * dirSign * (1f - eased)
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
            }
        }
    }
}

/**
 * Standalone, scalar-phase Material 3 Expressive transition shell for KeePass database creation.
 *
 * Security & lifecycle invariants (designed as a direct production reference):
 * - Only the scalar [isCreatePage] phase and [formSessionId] participate in transitions; no draft
 *   or credential values are ever snapshotted or retained in transition state.
 * - Entering (`false -> true`): [managerContent] recedes and is immediately pointer-blocked at
 *   frame 0 so old cards/sheets cannot be re-tapped; once settled, [managerContent] unmounts while
 *   keeping scroll position externally.
 * - Returning (`true -> false`): [createContent] is unmounted in the exact same composition frame
 *   (frame 0) with zero exit delay, immediately disposing all password fields and local state;
 *   [managerContent] is immediately visible and interactive from frame 0 as it glides back from
 *   its receded scale/parallax offset, accompanied only by a subtle translucent directional tonal
 *   veil (max alpha <= 0.12) with zero text or credentials.
 * - Interruption: rapid back / re-enter smoothly reverses from live progress and velocity.
 * - Reduced motion: snaps synchronously to the target stable state with zero intermediate frames.
 */
@Composable
fun KeePassCreateMotionHost(
    isCreatePage: Boolean,
    formSessionId: Long,
    variant: CreateMotionVariant,
    reduceMotion: Boolean,
    pageBackgroundColor: Color,
    launchedFromSheet: Boolean = false,
    modifier: Modifier = Modifier,
    managerContent: @Composable () -> Unit,
    createContent: @Composable CreateMotionScope.() -> Unit,
) {
    val motionEnabled = createMotionEnabled(reduceMotion)
    val progress = remember { Animatable(if (isCreatePage) 1f else 0f) }

    LaunchedEffect(isCreatePage, variant, motionEnabled) {
        val target = if (isCreatePage) 1f else 0f
        if (!motionEnabled) {
            progress.snapTo(target)
        } else if (progress.value != target) {
            progress.animateTo(
                targetValue = target,
                animationSpec = variant.springSpec(entering = isCreatePage),
            )
        }
    }

    val readProgress: () -> Float = {
        if (!motionEnabled) {
            if (isCreatePage) 1f else 0f
        } else {
            progress.value.coerceIn(0f, 1f)
        }
    }

    val isSettledAtCreate by remember(motionEnabled) {
        derivedStateOf { !motionEnabled || progress.value >= 0.999f }
    }
    val hasActiveExitProgress by remember(motionEnabled) {
        derivedStateOf { motionEnabled && progress.value > 0.001f }
    }
    val showManager = !(isCreatePage && isSettledAtCreate)
    val showExitVeil = !isCreatePage && hasActiveExitProgress

    val isDarkSurface = pageBackgroundColor.luminance() < 0.5f
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val dirSign = if (rtl) -1f else 1f
    val formScope = remember(variant, motionEnabled, isCreatePage) {
        CreateMotionScope(
            variant = variant,
            motionEnabled = motionEnabled,
            progressProvider = readProgress,
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(pageBackgroundColor),
    ) {
        // Layer 1: Non-sensitive database list backdrop.
        if (showManager) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (isCreatePage) Modifier.clearAndSetSemantics {} else Modifier),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = readProgress()
                            if (p <= 0.0005f) return@graphicsLayer
                            when (variant) {
                                CreateMotionVariant.RISING_SHEET -> {
                                    val scale = motionLerp(1f, 0.965f, p)
                                    scaleX = scale
                                    scaleY = scale
                                    translationY = -14.dp.toPx() * p
                                    if (isCreatePage) {
                                        alpha = motionLerp(1f, 0.30f, motionSmoothstep(0.0f, 0.48f, p))
                                        compositingStrategy = CompositingStrategy.ModulateAlpha
                                    }
                                }
                                CreateMotionVariant.SHARED_AXIS -> {
                                    val scale = motionLerp(1f, 0.985f, p)
                                    scaleX = scale
                                    scaleY = scale
                                    translationX = -28.dp.toPx() * dirSign * p
                                    if (isCreatePage) {
                                        // Clear manager foreground before incoming form text rises
                                        // so titles never double-expose.
                                        alpha = 1f - motionSmoothstep(0.0f, 0.34f, p)
                                        compositingStrategy = CompositingStrategy.ModulateAlpha
                                    }
                                }
                            }
                        },
                ) {
                    managerContent()
                }

                // Tonal depth scrim over the receding manager layer during enter only.
                // On return, the list stays immediately crisp underneath the subtle translucent veil.
                if (motionEnabled && isCreatePage) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val p = readProgress()
                                val maxScrim = if (launchedFromSheet) {
                                    // The outgoing source sheet already provides its own backdrop scrim.
                                    if (isDarkSurface) 0.10f else 0.06f
                                } else {
                                    when (variant) {
                                        CreateMotionVariant.RISING_SHEET -> if (isDarkSurface) 0.24f else 0.14f
                                        CreateMotionVariant.SHARED_AXIS -> if (isDarkSurface) 0.18f else 0.10f
                                    }
                                }
                                alpha = maxScrim * p
                            }
                            .background(Color.Black),
                    )
                }

                // Pointer shield: blocks any touch to the receding manager from frame 0 of entering.
                if (isCreatePage) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            },
                    )
                }
            }
        }

        // Layer 2: Live Create KeePass form (immediately unmounted at frame 0 on return).
        if (isCreatePage) {
            androidx.compose.runtime.key(formSessionId) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = readProgress()
                            if (p >= 0.9995f) return@graphicsLayer
                            val rem = 1f - p
                            when (variant) {
                                CreateMotionVariant.RISING_SHEET -> {
                                    val travelPx = minOf(size.height * 0.14f, 92.dp.toPx())
                                    translationY = travelPx * rem
                                    val scale = motionLerp(0.98f, 1f, p)
                                    scaleX = scale
                                    scaleY = scale
                                    transformOrigin = TransformOrigin(0.5f, 0.85f)
                                    val topRadius = (28f * rem).dp
                                    shape = RoundedCornerShape(
                                        topStart = topRadius,
                                        topEnd = topRadius,
                                    )
                                    clip = topRadius.value > 0.5f
                                    shadowElevation = 14.dp.toPx() * rem
                                    alpha = motionSmoothstep(0.0f, 0.14f, p)
                                }
                                CreateMotionVariant.SHARED_AXIS -> {
                                    val travelPx = minOf(size.width * 0.22f, 84.dp.toPx())
                                    translationX = travelPx * dirSign * rem
                                    val leadingRadius = (24f * rem).dp
                                    shape = RoundedCornerShape(
                                        topStart = leadingRadius,
                                        bottomStart = leadingRadius,
                                    )
                                    clip = leadingRadius.value > 0.5f
                                    shadowElevation = 12.dp.toPx() * rem
                                    alpha = motionSmoothstep(0.0f, 0.26f, p)
                                }
                            }
                        }
                        .background(pageBackgroundColor),
                ) {
                    formScope.createContent()
                }
            }
        }

        // Layer 3: Subtle translucent directional tonal veil (max alpha 0.12) during return.
        // Contains zero text/credentials, does not intercept touch, and keeps the returning
        // database list clearly legible from frame 0 (no opaque blank cover).
        if (showExitVeil) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag(CreateMotionTestTags.VEIL)
                    .graphicsLayer {
                        val p = readProgress()
                        val rem = 1f - p
                        val maxVeilAlpha = 0.12f
                        when (variant) {
                            CreateMotionVariant.RISING_SHEET -> {
                                val travelPx = minOf(size.height * 0.11f, 72.dp.toPx())
                                translationY = travelPx * rem
                                val scale = motionLerp(0.985f, 1f, p)
                                scaleX = scale
                                scaleY = scale
                                transformOrigin = TransformOrigin(0.5f, 0.85f)
                                val topRadius = (28f * rem).dp
                                shape = RoundedCornerShape(
                                    topStart = topRadius,
                                    topEnd = topRadius,
                                )
                                clip = topRadius.value > 0.5f
                                alpha = maxVeilAlpha * p
                            }
                            CreateMotionVariant.SHARED_AXIS -> {
                                val travelPx = minOf(size.width * 0.18f, 72.dp.toPx())
                                translationX = travelPx * dirSign * rem
                                val leadingRadius = (24f * rem).dp
                                shape = RoundedCornerShape(
                                    topStart = leadingRadius,
                                    bottomStart = leadingRadius,
                                )
                                clip = leadingRadius.value > 0.5f
                                alpha = maxVeilAlpha * p
                            }
                        }
                    }
                    .background(pageBackgroundColor),
            )
        }
    }
}

internal fun motionLerp(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

internal fun motionSmoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}
