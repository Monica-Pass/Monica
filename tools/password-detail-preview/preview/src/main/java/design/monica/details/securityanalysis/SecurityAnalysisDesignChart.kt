package design.monica.details.securityanalysis

import android.os.Build
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import design.monica.details.R
import kotlin.math.roundToInt

internal enum class StrengthTier(
    val index: Int,
    val testTag: String,
    val labelRes: Int,
) {
    WEAK(0, "analysis_strength_weak", R.string.sec_design_strength_weak),
    MEDIUM(1, "analysis_strength_medium", R.string.sec_design_strength_medium),
    STRONG(2, "analysis_strength_strong", R.string.sec_design_strength_strong),
    VERY_STRONG(3, "analysis_strength_very_strong", R.string.sec_design_strength_very_strong),
}

internal fun AnalysisStrength.countFor(tier: StrengthTier): Int = when (tier) {
    StrengthTier.WEAK -> weak
    StrengthTier.MEDIUM -> medium
    StrengthTier.STRONG -> strong
    StrengthTier.VERY_STRONG -> veryStrong
}

internal fun AnalysisStrengthPalette.colorFor(tier: StrengthTier): AnalysisTierColor = when (tier) {
    StrengthTier.WEAK -> weak
    StrengthTier.MEDIUM -> medium
    StrengthTier.STRONG -> strong
    StrengthTier.VERY_STRONG -> veryStrong
}

@Composable
internal fun formatStrengthPercent(count: Int, total: Int): String {
    if (count <= 0 || total <= 0) {
        return stringResource(R.string.sec_design_strength_percent, 0)
    }
    val pct = (count.toFloat() * 100f) / total.toFloat()
    return if (pct < 1f) {
        stringResource(R.string.sec_design_strength_less_than_one)
    } else {
        stringResource(R.string.sec_design_strength_percent, pct.roundToInt())
    }
}

/**
 * Material 3 Expressive password strength distribution:
 * - One sculpted solid-color segmented pill bar (`analysis_chart`) with fixed bounds.
 * - Subtle solid-color Gaussian ambient wash behind active segments on Android 12+ (zero gradients).
 * - One borderless typographic legend directly below with full-width rows that highlight cleanly
 *   as solid tonal pills when selected.
 */
@Composable
internal fun SecurityStrengthDistribution(
    strength: AnalysisStrength,
    selectedTier: StrengthTier?,
    motionEnabled: Boolean,
    onTierSelected: (StrengthTier) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val systemAnimatorsEnabled = remember(context, motionEnabled) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) > 0f
        }.getOrDefault(true)
    }
    val effectiveMotion = motionEnabled && systemAnimatorsEnabled

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StrengthSegmentedBar(
            strength = strength,
            selectedTier = selectedTier,
            motionEnabled = effectiveMotion,
            onTierSelected = onTierSelected,
        )
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            StrengthTier.entries.forEach { tier ->
                StrengthLegendRow(
                    tier = tier,
                    count = strength.countFor(tier),
                    total = strength.total,
                    selected = selectedTier == tier,
                    dimmed = selectedTier != null && selectedTier != tier,
                    motionEnabled = effectiveMotion,
                    onClick = { onTierSelected(tier) },
                )
            }
        }
    }
}

@Composable
private fun StrengthSegmentedBar(
    strength: AnalysisStrength,
    selectedTier: StrengthTier?,
    motionEnabled: Boolean,
    onTierSelected: (StrengthTier) -> Unit,
) {
    val palette = LocalAnalysisStrengthPalette.current
    val isDark = palette.cardSurface.luminance() < 0.5f
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val latestOnTierSelected by rememberUpdatedState(onTierSelected)

    val total = strength.total
    val targetShares = remember(strength) {
        if (total <= 0) floatArrayOf(0f, 0f, 0f, 0f)
        else floatArrayOf(
            strength.weak.toFloat() / total,
            strength.medium.toFloat() / total,
            strength.strong.toFloat() / total,
            strength.veryStrong.toFloat() / total,
        )
    }

    val entryProgress = remember { Animatable(if (motionEnabled && total > 0) 0f else 1f) }
    LaunchedEffect(motionEnabled) {
        if (!motionEnabled) {
            entryProgress.snapTo(1f)
        } else if (total > 0 && entryProgress.value < 1f) {
            entryProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = 560,
                    easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f),
                ),
            )
        } else {
            entryProgress.snapTo(1f)
        }
    }

    val shareSpec = if (motionEnabled) {
        spring<Float>(
            dampingRatio = 0.85f,
            stiffness = 260f,
            visibilityThreshold = 0.0005f,
        )
    } else {
        snap()
    }
    val focusSpec = if (motionEnabled) {
        spring<Float>(
            dampingRatio = 0.82f,
            stiffness = 380f,
            visibilityThreshold = 0.001f,
        )
    } else {
        snap()
    }

    val s0 by animateFloatAsState(targetShares[0], shareSpec, label = "shareWeak")
    val s1 by animateFloatAsState(targetShares[1], shareSpec, label = "shareMedium")
    val s2 by animateFloatAsState(targetShares[2], shareSpec, label = "shareStrong")
    val s3 by animateFloatAsState(targetShares[3], shareSpec, label = "shareVeryStrong")

    val f0 by animateFloatAsState(focusWeight(selectedTier, StrengthTier.WEAK), focusSpec, label = "focusWeak")
    val f1 by animateFloatAsState(focusWeight(selectedTier, StrengthTier.MEDIUM), focusSpec, label = "focusMedium")
    val f2 by animateFloatAsState(focusWeight(selectedTier, StrengthTier.STRONG), focusSpec, label = "focusStrong")
    val f3 by animateFloatAsState(focusWeight(selectedTier, StrengthTier.VERY_STRONG), focusSpec, label = "focusVeryStrong")

    val animatedShares = floatArrayOf(
        s0.coerceAtLeast(0f),
        s1.coerceAtLeast(0f),
        s2.coerceAtLeast(0f),
        s3.coerceAtLeast(0f),
    )
    val focusWeights = floatArrayOf(f0, f1, f2, f3)

    val tierAccents = remember(palette) {
        listOf(
            palette.weak.accent,
            palette.medium.accent,
            palette.strong.accent,
            palette.veryStrong.accent,
        )
    }
    val trackColor = palette.trackSurface

    val chartDescription = stringResource(
        R.string.sec_design_chart_description,
        strength.weak,
        strength.medium,
        strength.strong,
        strength.veryStrong,
    )

    val rawShareSum = animatedShares[0] + animatedShares[1] + animatedShares[2] + animatedShares[3]
    val normalizedShares = FloatArray(4) { i ->
        if (rawShareSum > 1f) animatedShares[i] / rawShareSum else animatedShares[i]
    }
    val entry = entryProgress.value.coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .testTag("analysis_chart")
            .semantics { contentDescription = chartDescription }
            .pointerInput(isRtl, total, targetShares) {
                detectTapGestures { offset ->
                    if (total <= 0) return@detectTapGestures
                    val width = size.width.toFloat().coerceAtLeast(1f)
                    val ltrX = if (isRtl) (width - offset.x) else offset.x
                    val gapPx = 4.dp.toPx()
                    val layout = computeSegmentSpans(targetShares, width, gapPx)
                    var bestTier: StrengthTier? = null
                    var bestDistance = Float.MAX_VALUE
                    for (i in 0..3) {
                        if (targetShares[i] <= 0f) continue
                        val start = layout.starts[i]
                        val end = layout.ends[i]
                        val dist = when {
                            ltrX in start..end -> 0f
                            ltrX < start -> start - ltrX
                            else -> ltrX - end
                        }
                        if (dist < bestDistance) {
                            bestDistance = dist
                            bestTier = StrengthTier.entries[i]
                        }
                    }
                    if (bestTier != null) {
                        latestOnTierSelected(bestTier)
                    }
                }
            },
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && rawShareSum > 0.001f) {
            Canvas(
                modifier = Modifier
                    .matchParentSize()
                    .blur(radius = 14.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded),
            ) {
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f) return@Canvas

                val layout = computeSegmentSpans(normalizedShares, w * entry, 4.dp.toPx())
                val haloHeight = 12.dp.toPx()
                val haloTop = (h - haloHeight) / 2f + 4.dp.toPx()
                val baseAlpha = if (isDark) 0.24f else 0.16f
                val selectedAlpha = if (isDark) 0.40f else 0.26f

                for (i in 0..3) {
                    val segW = layout.ends[i] - layout.starts[i]
                    if (segW <= 1f) continue
                    val focus = focusWeights[i]
                    val haloAlpha = when {
                        selectedTier == null -> baseAlpha
                        else -> (focus - 0.5f).coerceAtLeast(0f) * 2f * selectedAlpha
                    } * entry
                    if (haloAlpha <= 0.005f) continue

                    val mappedA = if (isRtl) w - layout.starts[i] else layout.starts[i]
                    val mappedB = if (isRtl) w - layout.ends[i] else layout.ends[i]
                    val leftX = minOf(mappedA, mappedB)
                    val rightX = maxOf(mappedA, mappedB)
                    val pillRadius = minOf((rightX - leftX) / 2f, haloHeight / 2f)

                    drawRoundRect(
                        color = tierAccents[i].copy(alpha = haloAlpha),
                        topLeft = Offset(leftX, haloTop),
                        size = Size(rightX - leftX, haloHeight),
                        cornerRadius = CornerRadius(pillRadius, pillRadius),
                    )
                }
            }
        }

        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            val baseBarHeight = 28.dp.toPx()
            val selectedBarHeight = 38.dp.toPx()
            val dimmedBarHeight = 20.dp.toPx()
            val centerY = h / 2f

            // Calm solid base track (also serves as the honest empty state when total == 0).
            val trackRadius = baseBarHeight / 2f
            drawRoundRect(
                color = trackColor,
                topLeft = Offset(0f, centerY - baseBarHeight / 2f),
                size = Size(w, baseBarHeight),
                cornerRadius = CornerRadius(trackRadius, trackRadius),
            )

            val layout = computeSegmentSpans(normalizedShares, w * entry, 4.dp.toPx())
            val firstVisible = (0..3).firstOrNull { (layout.ends[it] - layout.starts[it]) > 0.5f }
            val lastVisible = (3 downTo 0).firstOrNull { (layout.ends[it] - layout.starts[it]) > 0.5f }

            for (i in 0..3) {
                val segW = layout.ends[i] - layout.starts[i]
                if (segW <= 0.5f) continue

                val focus = focusWeights[i].coerceIn(0f, 1f)
                val segHeight = if (focus >= 0.5f) {
                    val t = (focus - 0.5f) * 2f
                    baseBarHeight + (selectedBarHeight - baseBarHeight) * t
                } else {
                    val t = focus * 2f
                    dimmedBarHeight + (baseBarHeight - dimmedBarHeight) * t
                }
                val segTop = centerY - segHeight / 2f

                val solidColor = if (focus >= 0.5f) {
                    tierAccents[i]
                } else {
                    val t = focus * 2f
                    lerp(trackColor, tierAccents[i], 0.34f + 0.66f * t)
                }

                val mappedA = if (isRtl) w - layout.starts[i] else layout.starts[i]
                val mappedB = if (isRtl) w - layout.ends[i] else layout.ends[i]
                val leftX = minOf(mappedA, mappedB)
                val rightX = maxOf(mappedA, mappedB)

                val isLeadingEdge = if (isRtl) i == lastVisible else i == firstVisible
                val isTrailingEdge = if (isRtl) i == firstVisible else i == lastVisible
                val innerCorner = (6.dp.toPx() + 2.dp.toPx() * (focus - 0.5f).coerceAtLeast(0f) * 2f)
                val maxR = minOf((rightX - leftX) / 2f, segHeight / 2f)
                val leftR = (if (isLeadingEdge) segHeight / 2f else innerCorner).coerceAtMost(maxR)
                val rightR = (if (isTrailingEdge) segHeight / 2f else innerCorner).coerceAtMost(maxR)

                val segPath = Path().apply {
                    addRoundRect(
                        RoundRect(
                            rect = Rect(leftX, segTop, rightX, segTop + segHeight),
                            topLeft = CornerRadius(leftR, leftR),
                            bottomLeft = CornerRadius(leftR, leftR),
                            topRight = CornerRadius(rightR, rightR),
                            bottomRight = CornerRadius(rightR, rightR),
                        ),
                    )
                }
                drawPath(path = segPath, color = solidColor)
            }
        }
    }
}

private class SegmentSpans(
    val starts: FloatArray,
    val ends: FloatArray,
)

private fun computeSegmentSpans(
    shares: FloatArray,
    totalWidth: Float,
    fullGap: Float,
): SegmentSpans {
    val starts = FloatArray(4)
    val ends = FloatArray(4)
    if (totalWidth <= 0f) return SegmentSpans(starts, ends)

    fun suffixShareSum(fromIndex: Int): Float {
        var acc = 0f
        for (k in fromIndex..3) acc += shares[k]
        return acc
    }

    var activeGapTotal = 0f
    for (i in 0..2) {
        val leftPresent = (shares[i] / 0.015f).coerceIn(0f, 1f)
        val rightPresent = (suffixShareSum(i + 1) / 0.015f).coerceIn(0f, 1f)
        activeGapTotal += fullGap * leftPresent * rightPresent
    }

    val usableWidth = (totalWidth - activeGapTotal).coerceAtLeast(0f)
    var cursorX = 0f
    for (i in 0..3) {
        val share = shares[i]
        val segW = usableWidth * share
        starts[i] = cursorX
        ends[i] = cursorX + segW
        if (i < 3) {
            val leftPresent = (share / 0.015f).coerceIn(0f, 1f)
            val rightPresent = (suffixShareSum(i + 1) / 0.015f).coerceIn(0f, 1f)
            cursorX = ends[i] + fullGap * leftPresent * rightPresent
        } else {
            cursorX = ends[i]
        }
    }
    return SegmentSpans(starts, ends)
}

private fun focusWeight(selected: StrengthTier?, tier: StrengthTier): Float = when {
    selected == null -> 0.5f
    selected == tier -> 1f
    else -> 0f
}

@Composable
private fun StrengthLegendRow(
    tier: StrengthTier,
    count: Int,
    total: Int,
    selected: Boolean,
    dimmed: Boolean,
    motionEnabled: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalAnalysisStrengthPalette.current
    val tierColor = palette.colorFor(tier)
    val colorScheme = MaterialTheme.colorScheme
    val colorSpec = if (motionEnabled) tween<Color>(durationMillis = 200) else snap()
    val sizeSpec = if (motionEnabled) {
        spring<Dp>(dampingRatio = 0.8f, stiffness = 420f)
    } else {
        snap()
    }

    val containerColor by animateColorAsState(
        targetValue = if (selected) tierColor.container else Color.Transparent,
        animationSpec = colorSpec,
        label = "legendRowBg",
    )
    val dotColor by animateColorAsState(
        targetValue = when {
            count <= 0 && selected -> tierColor.onContainer.copy(alpha = 0.55f)
            count <= 0 -> colorScheme.outlineVariant
            dimmed -> lerp(palette.trackSurface, tierColor.accent, 0.45f)
            else -> tierColor.accent
        },
        animationSpec = colorSpec,
        label = "legendDotColor",
    )
    val labelColor by animateColorAsState(
        targetValue = when {
            selected -> tierColor.onContainer
            dimmed -> colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            else -> colorScheme.onSurface
        },
        animationSpec = colorSpec,
        label = "legendLabelColor",
    )
    val countColor by animateColorAsState(
        targetValue = when {
            selected -> tierColor.onContainer
            dimmed -> colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            count <= 0 -> colorScheme.onSurfaceVariant
            else -> colorScheme.onSurface
        },
        animationSpec = colorSpec,
        label = "legendCountColor",
    )
    val percentColor by animateColorAsState(
        targetValue = when {
            selected -> tierColor.onContainer.copy(alpha = 0.84f)
            dimmed -> colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
            else -> colorScheme.onSurfaceVariant
        },
        animationSpec = colorSpec,
        label = "legendPercentColor",
    )
    val dotWidth by animateDpAsState(
        targetValue = if (selected) 14.dp else 10.dp,
        animationSpec = sizeSpec,
        label = "legendDotWidth",
    )

    val labelText = stringResource(tier.labelRes)
    val percentText = formatStrengthPercent(count, total)

    Surface(
        selected = selected,
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tier.testTag)
            .semantics(mergeDescendants = true) {
                this.selected = selected
                this.toggleableState = ToggleableState(selected)
                contentDescription = "$labelText $count ($percentText)"
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier.width(14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = dotWidth, height = 10.dp)
                        .background(color = dotColor, shape = CircleShape),
                )
            }
            Text(
                text = labelText,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = labelColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.Bold,
                    ),
                    color = countColor,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = percentText,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFeatureSettings = "tnum",
                    ),
                    color = percentColor,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.widthIn(min = 40.dp),
                )
            }
        }
    }
}
