package design.monica.details.swipedesign

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.toPath
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import kotlinx.coroutines.launch
import kotlin.math.hypot

/** Track the exposed strip in the draw phase, independently of text size and layout direction. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SwipeActionReveal(
    revealPx: () -> Float,
    thresholdPx: Float,
    icon: ImageVector,
    destructive: Boolean,
    armed: Boolean,
    motionEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val layoutDirection = LocalLayoutDirection.current
    val isRtl = layoutDirection == LayoutDirection.Rtl
    val isLight = colorScheme.surface.luminance() > 0.5f
    val motion = remember { MotionScheme.expressive() }

    val safeThresholdPx = thresholdPx.coerceAtLeast(1f)
    val currentRevealPx by rememberUpdatedState(revealPx)

    val armedSpatial = remember(destructive) { Animatable(if (armed) 1f else 0f) }
    val armedEffects = remember(destructive) { Animatable(if (armed) 1f else 0f) }
    val detentPulse = remember(destructive) { Animatable(0f) }
    var previousArmed by remember(destructive) { mutableStateOf(armed) }

    LaunchedEffect(armed, motionEnabled) {
        val target = if (armed) 1f else 0f
        val justArmed = armed && !previousArmed
        previousArmed = armed
        if (!motionEnabled) {
            armedSpatial.snapTo(target)
            armedEffects.snapTo(target)
            detentPulse.snapTo(0f)
            return@LaunchedEffect
        }
        launch {
            armedSpatial.animateTo(
                targetValue = target,
                animationSpec = if (armed) motion.fastSpatialSpec() else motion.defaultSpatialSpec(),
            )
        }
        launch {
            armedEffects.animateTo(
                targetValue = target,
                animationSpec = if (armed) motion.fastEffectsSpec() else motion.defaultEffectsSpec(),
            )
        }
        if (justArmed) {
            launch {
                detentPulse.snapTo(0f)
                detentPulse.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = 1100f,
                    ),
                )
                detentPulse.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = 0.62f,
                        stiffness = 460f,
                    ),
                )
            }
        } else {
            launch {
                detentPulse.animateTo(0f, animationSpec = motion.fastEffectsSpec())
            }
        }
    }

    val baseWellColor = if (isLight) colorScheme.surfaceContainerHigh else colorScheme.surfaceContainerLow
    val tonalTrackColor = if (destructive) colorScheme.errorContainer else colorScheme.primaryContainer
    val armedTrackColor = if (destructive) colorScheme.error else colorScheme.primary
    val emblemContentColor = if (destructive) colorScheme.onErrorContainer else colorScheme.onPrimaryContainer
    val unarmedEmblemBg = emblemContentColor.copy(alpha = if (isLight) 0.12f else 0.16f)
    val armedEmblemBg = tonalTrackColor

    val armedPolygon = if (destructive) MaterialShapes.Cookie7Sided else MaterialShapes.Clover4Leaf
    val emblemMorph = remember(destructive) { Morph(MaterialShapes.Circle, armedPolygon) }
    val armedEndShape = armedPolygon.toShape()

    // Foreground moves toward logical start when destructive (exposing logical end),
    // and toward logical end when non-destructive (exposing logical start).
    val revealedOnPhysicalRight = destructive != isRtl
    val pullSign = if (revealedOnPhysicalRight) -1f else 1f

    fun readReveal() = currentRevealPx().coerceAtLeast(0f)

    BoxWithConstraints(
        modifier = modifier.clipToBounds().drawBehind {
            val reveal = readReveal()
            val progress = (reveal / safeThresholdPx).coerceIn(0f, 1f)
            drawRect(baseWellColor)
            drawRect(tonalTrackColor, alpha = lerpFloat(0.28f, 1f, easeOutCubic(progress / 0.72f)))
            val effects = armedEffects.value
            if (effects > 0f) {
                val half = reveal * 0.5f
                val radius = hypot(half, size.height * 0.5f) + 10.dp.toPx()
                drawCircle(
                    color = armedTrackColor,
                    radius = radius * armedSpatial.value.coerceAtLeast(0f),
                    center = Offset(if (revealedOnPhysicalRight) size.width - half else half, size.height * 0.5f),
                    alpha = (effects * 1.35f).coerceIn(0f, 1f),
                )
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        val cardWidthPx = constraints.maxWidth.toFloat()
        val emblemSizeDp = if (maxHeight < 64.dp) 36.dp else 44.dp
        val iconSizeDp = if (maxHeight < 64.dp) 20.dp else 24.dp
        val emblemRevealSpanPx = with(androidx.compose.ui.platform.LocalDensity.current) { (emblemSizeDp + 12.dp).toPx() }

        Box(
            modifier = Modifier
                .size(emblemSizeDp)
                .graphicsLayer {
                    val reveal = readReveal()
                    val progress = (reveal / safeThresholdPx).coerceIn(0f, 2f)
                    val overpull = (progress - 1f).coerceIn(0f, 1f)
                    val revealRatio = (reveal / emblemRevealSpanPx).coerceIn(0f, 1f)
                    val spatial = armedSpatial.value
                    val pulse = detentPulse.value

                    val entryScale = if (motionEnabled) {
                        lerpFloat(0.54f, 1f, easeOutCubic(revealRatio))
                    } else {
                        lerpFloat(0.86f, 1f, revealRatio)
                    }
                    val armedBoost = if (motionEnabled) {
                        1f + 0.055f * spatial + 0.11f * pulse
                    } else {
                        1f
                    }
                    val elasticX = if (motionEnabled) 1f + overpull * 0.06f else 1f
                    val elasticY = if (motionEnabled) 1f - overpull * 0.035f else 1f

                    val morphFraction = spatial.coerceIn(0f, 1f)
                    val emblemShape = when {
                        morphFraction <= 0.002f -> CircleShape
                        morphFraction >= 0.998f -> armedEndShape
                        else -> SwipeMorphPolygonShape(emblemMorph, morphFraction)
                    }

                    translationX = pullSign * (reveal - cardWidthPx) * 0.5f
                    scaleX = (entryScale * armedBoost * elasticX).coerceAtLeast(0.01f)
                    scaleY = (entryScale * armedBoost * elasticY).coerceAtLeast(0.01f)
                    rotationZ = if (motionEnabled) {
                        pullSign * (spatial * 18f + overpull * 11f)
                    } else {
                        0f
                    }
                    alpha = smoothStep(0.14f, 0.56f, revealRatio)
                    shape = emblemShape
                    clip = true
                },
            contentAlignment = Alignment.Center,
        ) {
            // Unarmed subtle tonal circle layer.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(unarmedEmblemBg),
            )
            // Armed high-contrast medallion fill.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = armedEffects.value.coerceIn(0f, 1f) }
                    .background(armedEmblemBg),
            )
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = emblemContentColor,
                modifier = Modifier
                    .size(iconSizeDp)
                    .graphicsLayer {
                        if (!motionEnabled) return@graphicsLayer
                        val reveal = readReveal()
                        val overpull = ((reveal / safeThresholdPx) - 1f).coerceIn(0f, 1f)
                        val spatial = armedSpatial.value
                        val pulse = detentPulse.value
                        // Counter-rotate to keep icon upright, plus subtle confirm tilt on detent.
                        val parentRotation = pullSign * (spatial * 18f + overpull * 11f)
                        rotationZ = -parentRotation + pullSign * pulse * 6.5f
                        val iconScale = (1f + pulse * 0.06f + overpull * 0.04f).coerceAtLeast(0.01f)
                        scaleX = iconScale
                        scaleY = iconScale
                    },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private class SwipeMorphPolygonShape(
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
        val bounds = path.getBounds()
        path.translate(size.center - bounds.center)
        return Outline.Generic(path)
    }
}

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

private fun easeOutCubic(t: Float): Float {
    val inv = 1f - t.coerceIn(0f, 1f)
    return 1f - inv * inv * inv
}

private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}
