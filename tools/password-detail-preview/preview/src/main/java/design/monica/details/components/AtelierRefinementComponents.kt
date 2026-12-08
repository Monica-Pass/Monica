package design.monica.details.components

import android.animation.ValueAnimator
import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import design.monica.details.model.AtelierRefinement
import design.monica.details.model.AtelierTestTags
import design.monica.details.model.TotpFixture
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

// ============================================================================
// Motion Physics — Adapted from Monica's BitwardenVaultMotion
// ============================================================================

private const val AtelierSpatialStiffness = 410f
private const val AtelierExpressiveStiffness = 420f
private const val AtelierExpressiveDamping = 0.78f
private const val AtelierVisibilityThreshold = 0.001f

const val FIXED_SINGLE_LINE_MASK = "••••••••"

fun atelierMotionEnabled(reduceMotionOverride: Boolean): Boolean =
    !reduceMotionOverride && ValueAnimator.areAnimatorsEnabled()

@Stable
class AtelierSecretMotion(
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

    val retainsBody: Boolean
        get() = if (enabled) visibility.currentState || visibility.targetState || !visibility.isIdle else targetExpanded
}

@Composable
fun rememberAtelierSecretMotion(
    expanded: Boolean,
    motionEnabled: Boolean,
    stateKey: Any = Unit,
): AtelierSecretMotion {
    val visibility = remember(motionEnabled, stateKey) { MutableTransitionState(expanded) }
    visibility.targetState = expanded
    val transition = updateTransition(visibility, label = "atelierSecretMotion")

    val spatial = transition.animateFloat(
        transitionSpec = {
            if (!motionEnabled) {
                snap()
            } else {
                spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = AtelierSpatialStiffness,
                    visibilityThreshold = AtelierVisibilityThreshold,
                )
            }
        },
        label = "atelierSpatialProgress",
    ) { open -> if (open) 1f else 0f }

    val expressive = transition.animateFloat(
        transitionSpec = {
            if (!motionEnabled) {
                snap()
            } else {
                spring(
                    dampingRatio = AtelierExpressiveDamping,
                    stiffness = AtelierExpressiveStiffness,
                    visibilityThreshold = AtelierVisibilityThreshold,
                )
            }
        },
        label = "atelierExpressiveProgress",
    ) { open -> if (open) 1f else 0f }

    return remember(motionEnabled, expanded, spatial, expressive, visibility) {
        AtelierSecretMotion(
            enabled = motionEnabled,
            targetExpanded = expanded,
            spatialState = spatial,
            expressiveState = expressive,
            visibility = visibility,
        )
    }
}

/**
 * Single measured height transition for sensitive secret values.
 *
 * - Expands smoothly on the critically damped spatial spring (damping=1, stiffness=410) while
 *   translating plaintext by -12dp*(1-p) and scaling 0.97+0.03*p from top-start (RTL-aware).
 * - On hide, unmounts plaintext IMMEDIATELY on frame 0 (no exit-fade residue) while the empty
 *   slot height smoothly finishes shrinking back to the exact 1-line mask height.
 * - Never nest another height animation around this composable.
 */
@Composable
fun AtelierExpandableSecretSlot(
    revealed: Boolean,
    motion: AtelierSecretMotion,
    stateKey: Any,
    modifier: Modifier = Modifier,
    collapsedContent: @Composable () -> Unit,
    expandedContent: @Composable () -> Unit,
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val fontScale = LocalDensity.current.fontScale
    val collapsedHeightRef = remember(stateKey, fontScale) { IntArray(1) }
    val expandedHeightRef = remember(stateKey, fontScale) { IntArray(1) }

    Layout(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds(),
        content = {
            Box(modifier = Modifier.fillMaxWidth()) {
                if (revealed) {
                    expandedContent()
                } else {
                    collapsedContent()
                }
            }
        },
    ) { measurables, constraints ->
        val placeable = measurables.single().measure(
            constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity),
        )
        val p = motion.spatialProgress()
        if (revealed) {
            expandedHeightRef[0] = placeable.height
        } else {
            collapsedHeightRef[0] = placeable.height
        }
        val collapsedH = if (collapsedHeightRef[0] > 0) collapsedHeightRef[0] else placeable.height
        val expandedH = if (expandedHeightRef[0] > 0) expandedHeightRef[0] else placeable.height

        val rawHeight = if (revealed) {
            atelierLerpFloat(collapsedH.toFloat(), expandedH.toFloat(), p).roundToInt()
        } else {
            val fromH = maxOf(collapsedH, expandedH)
            atelierLerpFloat(collapsedH.toFloat(), fromH.toFloat(), p).roundToInt()
        }
        val height = constraints.constrainHeight(rawHeight.coerceAtLeast(collapsedH))
        val width = constraints.constrainWidth(placeable.width)

        layout(width, height) {
            if (revealed) {
                placeable.placeRelativeWithLayer(
                    x = 0,
                    y = (-12.dp.toPx() * (1f - p)).roundToInt(),
                ) {
                    val scale = 0.97f + 0.03f * p
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(if (rtl) 1f else 0f, 0f)
                }
            } else {
                placeable.placeRelative(0, 0)
            }
        }
    }
}

/**
 * Single measured height reveal for non-secret expandable sections (attachments, history, custom fields).
 */
@Composable
fun AtelierExpandableBody(
    motion: AtelierSecretMotion,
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

@Composable
fun AtelierSingleLineMaskText(
    color: Color,
    style: TextStyle = MaterialTheme.typography.titleMedium,
    testTagValue: String? = AtelierTestTags.SECRET_TEXT,
    modifier: Modifier = Modifier,
) {
    val taggedModifier = if (testTagValue != null) modifier.testTag(testTagValue) else modifier
    Text(
        text = FIXED_SINGLE_LINE_MASK,
        style = style.copy(
            fontFamily = FontFamily.Monospace,
            letterSpacing = 2.4.sp,
        ),
        color = color,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        modifier = taggedModifier.fillMaxWidth(),
    )
}

@Composable
fun AtelierPlaintextSecretText(
    secret: String,
    baseColor: Color,
    digitColor: Color,
    symbolColor: Color,
    style: TextStyle = MaterialTheme.typography.titleMedium,
    testTagValue: String? = AtelierTestTags.SECRET_TEXT,
    modifier: Modifier = Modifier,
) {
    val taggedModifier = if (testTagValue != null) modifier.testTag(testTagValue) else modifier
    Text(
        text = buildSyntaxSecret(
            secret = secret,
            baseColor = baseColor,
            digitColor = digitColor,
            symbolColor = symbolColor,
        ),
        style = style.copy(
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.5.sp,
        ),
        modifier = taggedModifier.fillMaxWidth(),
    )
}

// ============================================================================
// Expressive Morphing Polygon Helpers (Official MaterialShapes + Morph)
// ============================================================================

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private class AtelierMorphShape(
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal class CachedMorphChain(
    private val polygons: List<RoundedPolygon>,
) {
    private val morphs: List<Morph> = List((polygons.size - 1).coerceAtLeast(1)) { idx ->
        Morph(polygons[idx], polygons[idx + 1])
    }

    fun buildScaledPath(
        progress: Float,
        canvasSize: Size,
        insetPx: Float = 0f,
        scaleFactor: Float = 1f,
    ): Path {
        val clamped = progress.coerceIn(0f, 1f)
        val count = morphs.size
        val scaled = clamped * count
        val segIndex = scaled.toInt().coerceIn(0, count - 1)
        val localT = (scaled - segIndex).coerceIn(0f, 1f)
        val path = morphs[segIndex].toPath(localT)
        val targetDim = ((minOf(canvasSize.width, canvasSize.height) - insetPx * 2f) * scaleFactor)
            .coerceAtLeast(1f)
        path.transform(Matrix().apply { scale(targetDim, targetDim) })
        path.translate(canvasSize.center - path.getBounds().center)
        return path
    }
}

/**
 * Eye reveal/hide toggle whose container morphs smoothly between Circle (hidden) and Cookie6Sided
 * (revealed) on the expressive spring (damping=0.78, stiffness=420) while keeping a fixed 48dp hit target.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AtelierMorphingEyeButton(
    revealed: Boolean,
    motion: AtelierSecretMotion,
    onClick: () -> Unit,
    containerColor: Color,
    revealedContainerColor: Color,
    contentColor: Color,
    revealedContentColor: Color,
    motionEnabled: Boolean,
    testTagValue: String? = AtelierTestTags.SECRET_TOGGLE,
    modifier: Modifier = Modifier,
) {
    val morph = remember { Morph(MaterialShapes.Circle, MaterialShapes.Cookie6Sided) }
    val colorSpec = if (motionEnabled) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()
    val bg by animateColorAsState(
        targetValue = if (revealed) revealedContainerColor else containerColor,
        animationSpec = colorSpec,
        label = "atelierEyeBg",
    )
    val fg by animateColorAsState(
        targetValue = if (revealed) revealedContentColor else contentColor,
        animationSpec = colorSpec,
        label = "atelierEyeFg",
    )
    val description = if (revealed) "隐藏密码" else "显示密码"
    val taggedModifier = if (testTagValue != null) modifier.testTag(testTagValue) else modifier

    Box(
        modifier = taggedModifier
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
        Box(
            modifier = Modifier
                .size(38.dp)
                .graphicsLayer {
                    val p = motion.expressiveProgress().coerceIn(0f, 1f)
                    shape = AtelierMorphShape(morph, p)
                    clip = true
                }
                .background(bg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * Single continuous chevron toggle for collapsible detail sections, driven by [AtelierSecretMotion].
 */
@Composable
fun AtelierSectionToggleIndicator(
    motion: AtelierSecretMotion,
    modifier: Modifier = Modifier,
) {
    val restContainer = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f)
    val expandedContainer = MaterialTheme.colorScheme.secondaryContainer
    val collapsedTint = MaterialTheme.colorScheme.onSurfaceVariant
    val expandedTint = MaterialTheme.colorScheme.onSecondaryContainer
    val dirSign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val chevron = remember { Path() }

    Canvas(
        modifier = modifier
            .size(30.dp)
            .graphicsLayer {
                val spin = motion.expressiveProgress()
                rotationZ = 360f * spin * dirSign
            },
    ) {
        val spatial = motion.spatialProgress()
        val spin = motion.expressiveProgress().coerceIn(0f, 1f)
        val cornerFraction = atelierLerpFloat(0.34f, 0.50f, spatial)
        val radius = size.minDimension * cornerFraction
        drawRoundRect(
            color = lerp(restContainer, expandedContainer, atelierSmoothstep(0.04f, 0.72f, spatial)),
            cornerRadius = CornerRadius(radius, radius),
        )
        val morph = atelierSmoothstep(0.16f, 0.84f, spin)
        val halfWidth = 4.8.dp.toPx()
        val bend = halfWidth * 0.52f * (1f - 2f * morph)
        chevron.reset()
        chevron.moveTo(center.x - halfWidth, center.y - bend)
        chevron.lineTo(center.x, center.y + bend)
        chevron.lineTo(center.x + halfWidth, center.y - bend)
        drawPath(
            path = chevron,
            color = lerp(collapsedTint, expandedTint, spatial),
            style = Stroke(
                width = 1.9.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}

// ============================================================================
// Live Running TOTP Countdown + Pure Solid-Fill M3E Morphing Card
// ============================================================================

@Immutable
data class LiveTotpTick(
    val remainingSeconds: Int,
    val periodSeconds: Int,
    val remainingFraction: Float,
    val cycleIndex: Int,
    val displayCode: String,
    val nextCode: String,
    val isUrgent: Boolean,
)

private fun fictionalCodeAtCycle(baseCode: String, cycleIndex: Int): String {
    if (cycleIndex <= 0) return baseCode
    var state = (baseCode.hashCode().toLong() and 0xFFFFFFFFL) xor 0x9E3779B97F4A7C15UL.toLong()
    var prev = baseCode
    var current = baseCode
    repeat(cycleIndex) { step ->
        var candidate: String
        var salt = 0L
        do {
            state = state * 6364136223846793005L + 1442695040888963407L + (step + 1L) * 1013904223L + salt
            val sixDigits = (((state ushr 16) and 0x7FFFFFFFL) % 1_000_000L).toInt()
            val padded = sixDigits.toString().padStart(6, '0')
            candidate = "${padded.substring(0, 3)} ${padded.substring(3, 6)}"
            salt += 7919L
        } while (candidate == prev)
        prev = candidate
        current = candidate
    }
    return current
}

@Composable
fun rememberLiveTotpTick(
    totp: TotpFixture,
    countdownStartOverride: Int,
    motionEnabled: Boolean,
): LiveTotpTick {
    val periodSeconds = totp.periodSeconds.coerceAtLeast(1)
    val startSeconds = countdownStartOverride.coerceIn(1, periodSeconds)
    val periodMs = periodSeconds * 1000L
    val initialOffsetMs = (periodSeconds - startSeconds) * 1000L

    var tick by remember(totp.codeFormatted, startSeconds, periodSeconds) {
        val cycle0Current = fictionalCodeAtCycle(totp.codeFormatted, 0)
        val cycle0Next = fictionalCodeAtCycle(totp.codeFormatted, 1)
        mutableStateOf(
            LiveTotpTick(
                remainingSeconds = startSeconds,
                periodSeconds = periodSeconds,
                remainingFraction = startSeconds.toFloat() / periodSeconds.toFloat(),
                cycleIndex = 0,
                displayCode = cycle0Current,
                nextCode = cycle0Next,
                isUrgent = startSeconds <= 5,
            ),
        )
    }

    LaunchedEffect(totp.codeFormatted, startSeconds, periodSeconds, motionEnabled) {
        val startedAtMs = SystemClock.elapsedRealtime()
        var cachedCycle = 0
        var cachedCurrent = fictionalCodeAtCycle(totp.codeFormatted, 0)
        var cachedNext = fictionalCodeAtCycle(totp.codeFormatted, 1)

        fun sampleNow(): LiveTotpTick {
            val elapsedMs = (SystemClock.elapsedRealtime() - startedAtMs).coerceAtLeast(0L)
            val timelineMs = initialOffsetMs + elapsedMs
            val cycleIndex = (timelineMs / periodMs).toInt()
            if (cycleIndex != cachedCycle) {
                cachedCycle = cycleIndex
                cachedCurrent = fictionalCodeAtCycle(totp.codeFormatted, cycleIndex)
                cachedNext = fictionalCodeAtCycle(totp.codeFormatted, cycleIndex + 1)
            }
            val intoCycleMs = timelineMs % periodMs
            val remainingMs = periodMs - intoCycleMs
            val remainSec = ceil(remainingMs / 1000.0).toInt().coerceIn(1, periodSeconds)
            val fraction = (remainingMs.toFloat() / periodMs.toFloat()).coerceIn(0f, 1f)
            return LiveTotpTick(
                remainingSeconds = remainSec,
                periodSeconds = periodSeconds,
                remainingFraction = fraction,
                cycleIndex = cycleIndex,
                displayCode = cachedCurrent,
                nextCode = cachedNext,
                isUrgent = remainSec <= 5,
            )
        }

        if (motionEnabled) {
            while (true) {
                withFrameNanos {
                    tick = sampleNow()
                }
            }
        } else {
            while (true) {
                tick = sampleNow()
                delay(250L)
            }
        }
    }

    return tick
}

@Composable
private fun rememberSmoothedMorphElapsed(
    tick: LiveTotpTick,
    motionEnabled: Boolean,
): Float {
    val targetElapsed = (1f - tick.remainingFraction).coerceIn(0f, 1f)
    val resetBlend = remember { Animatable(0f) }
    var lastCycle by remember { mutableStateOf(tick.cycleIndex) }

    LaunchedEffect(tick.cycleIndex, motionEnabled) {
        if (tick.cycleIndex != lastCycle) {
            lastCycle = tick.cycleIndex
            if (motionEnabled) {
                resetBlend.snapTo(1f)
                resetBlend.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = AtelierExpressiveDamping,
                        stiffness = AtelierExpressiveStiffness,
                        visibilityThreshold = AtelierVisibilityThreshold,
                    ),
                )
            } else {
                resetBlend.snapTo(0f)
            }
        }
    }

    val effectiveBlend = if (motionEnabled && tick.cycleIndex != lastCycle) {
        1f
    } else {
        resetBlend.value.coerceIn(0f, 1f)
    }
    return atelierLerpFloat(targetElapsed, 1f, effectiveBlend)
}

/**
 * Clean TOTP card shared across all 3 Atelier refinements:
 * - Pure solid-fill official M3E morphing polygon (no stroke, no water level, no gradient, no outer ring)
 *   with centered upright remaining seconds.
 * - Large bold current code + understated "Next XXX YYY" row below; no algorithm/issuer header or copy button.
 * - Tapping anywhere on the card emits local preview feedback matching the live displayed code.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AtelierSolidMorphTotpCard(
    totp: TotpFixture,
    refinement: AtelierRefinement,
    countdownStart: Int,
    motionEnabled: Boolean,
    onCopyCurrentCode: (String) -> Unit,
    cardTag: String = AtelierTestTags.TOTP_CARD,
    morphTag: String = AtelierTestTags.TOTP_MORPH,
    countdownTag: String = AtelierTestTags.TOTP_COUNTDOWN,
    codeTag: String = AtelierTestTags.TOTP_CODE,
    nextTag: String = AtelierTestTags.TOTP_NEXT,
    modifier: Modifier = Modifier,
) {
    val tick = rememberLiveTotpTick(totp, countdownStart, motionEnabled)
    val morphElapsed = rememberSmoothedMorphElapsed(tick, motionEnabled)
    val morphChain = remember(refinement) {
        when (refinement) {
            AtelierRefinement.DOCK -> CachedMorphChain(
                listOf(
                    MaterialShapes.Sunny,
                    MaterialShapes.Cookie9Sided,
                    MaterialShapes.Cookie6Sided,
                    MaterialShapes.Pentagon,
                    MaterialShapes.SoftBurst,
                ),
            )
            AtelierRefinement.INLINE -> CachedMorphChain(
                listOf(
                    MaterialShapes.Cookie9Sided,
                    MaterialShapes.Cookie7Sided,
                    MaterialShapes.Clover4Leaf,
                    MaterialShapes.Gem,
                ),
            )
            AtelierRefinement.COMPANION -> CachedMorphChain(
                listOf(
                    MaterialShapes.SoftBurst,
                    MaterialShapes.Cookie9Sided,
                    MaterialShapes.Cookie6Sided,
                    MaterialShapes.Clover4Leaf,
                    MaterialShapes.Pentagon,
                ),
            )
        }
    }

    val colorSpec = if (motionEnabled) MaterialTheme.motionScheme.fastEffectsSpec<Color>() else snap()
    val containerColor by animateColorAsState(
        targetValue = if (tick.isUrgent) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.tertiaryContainer,
        animationSpec = colorSpec,
        label = "totpSolidBg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (tick.isUrgent) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onTertiaryContainer,
        animationSpec = colorSpec,
        label = "totpSolidFg",
    )
    val accentColor by animateColorAsState(
        targetValue = if (tick.isUrgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
        animationSpec = colorSpec,
        label = "totpSolidAccent",
    )
    val onAccentColor by animateColorAsState(
        targetValue = if (tick.isUrgent) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onTertiary,
        animationSpec = colorSpec,
        label = "totpSolidOnAccent",
    )

    val fontScale = LocalDensity.current.fontScale
    val codeFontSize = if (fontScale >= 1.35f) 24.sp else 28.sp
    val codeLetterSpacing = if (fontScale >= 1.35f) 1.4.sp else 2.2.sp
    val badgeSize = when (refinement) {
        AtelierRefinement.DOCK -> 56.dp
        AtelierRefinement.INLINE -> 56.dp
        AtelierRefinement.COMPANION -> 60.dp
    }
    val shapeScale = if (refinement == AtelierRefinement.COMPANION) {
        atelierLerpFloat(0.84f, 1.0f, 1f - morphElapsed)
    } else {
        1.0f
    }

    val morphBadge: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .size(badgeSize)
                .testTag(morphTag),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val path = morphChain.buildScaledPath(
                    progress = morphElapsed,
                    canvasSize = size,
                    insetPx = 1.dp.toPx(),
                    scaleFactor = shapeScale,
                )
                drawPath(path = path, color = accentColor)
            }
            Text(
                text = "${tick.remainingSeconds}s",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                ),
                color = onAccentColor,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.testTag(countdownTag),
            )
        }
    }

    val codeColumn: @Composable (Modifier) -> Unit = { colModifier ->
        Column(
            modifier = colModifier,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = tick.displayCode,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = codeFontSize,
                    lineHeight = codeFontSize * 1.18f,
                    letterSpacing = codeLetterSpacing,
                    fontWeight = FontWeight.Bold,
                ),
                color = contentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag(codeTag),
            )
            Text(
                text = "Next  ${tick.nextCode}",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.8.sp,
                ),
                color = contentColor.copy(alpha = 0.68f),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag(nextTag),
            )
        }
    }

    Surface(
        onClick = { onCopyCurrentCode(tick.displayCode) },
        shape = RoundedCornerShape(24.dp),
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier
            .fillMaxWidth()
            .testTag(cardTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (refinement == AtelierRefinement.DOCK) {
                morphBadge()
                codeColumn(Modifier.weight(1f))
            } else {
                codeColumn(Modifier.weight(1f))
                morphBadge()
            }
        }
    }
}

// ============================================================================
// Production ActionStrip Replica (Matched verbatim to Monica ActionStrip.kt)
// ============================================================================

@Immutable
data class PreviewActionStripItem(
    val icon: ImageVector,
    val contentDescription: String,
    val onClick: () -> Unit,
    val tint: Color? = null,
    val enabled: Boolean = true,
    val testTag: String? = null,
)

@Composable
fun PreviewActionStrip(
    actions: List<PreviewActionStripItem>,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
) {
    Surface(
        modifier = modifier.height(56.dp),
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        shadowElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            actions.forEach { action ->
                val buttonModifier = if (action.testTag != null) {
                    Modifier.testTag(action.testTag)
                } else {
                    Modifier
                }
                IconButton(
                    onClick = action.onClick,
                    enabled = action.enabled,
                    modifier = buttonModifier,
                ) {
                    Icon(
                        imageVector = action.icon,
                        contentDescription = action.contentDescription,
                        tint = action.tint ?: LocalContentColor.current,
                    )
                }
            }
        }
    }
}

/**
 * Exact production PasswordDetailScreen ActionStrip:
 * Favorite (toggles fictional state), Edit, Archive, Delete (empty preview callbacks).
 */
@Composable
fun AtelierProductionActionStrip(
    state: DetailInteractiveState,
    modifier: Modifier = Modifier,
) {
    PreviewActionStrip(
        actions = listOf(
            PreviewActionStripItem(
                icon = if (state.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                contentDescription = "收藏",
                onClick = { state.toggleFavorite() },
                tint = if (state.isFavorite) MaterialTheme.colorScheme.primary else null,
                testTag = AtelierTestTags.ACTION_FAVORITE,
            ),
            PreviewActionStripItem(
                icon = Icons.Filled.Edit,
                contentDescription = "编辑",
                onClick = {},
                testTag = AtelierTestTags.ACTION_EDIT,
            ),
            PreviewActionStripItem(
                icon = Icons.Default.Archive,
                contentDescription = "归档",
                onClick = {},
                testTag = AtelierTestTags.ACTION_ARCHIVE,
            ),
            PreviewActionStripItem(
                icon = Icons.Filled.Delete,
                contentDescription = "删除",
                onClick = {},
                tint = MaterialTheme.colorScheme.error,
                testTag = AtelierTestTags.ACTION_DELETE,
            ),
        ),
        modifier = modifier.testTag(AtelierTestTags.ACTION_BAR),
        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
    )
}

internal fun atelierLerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

internal fun atelierSmoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}
