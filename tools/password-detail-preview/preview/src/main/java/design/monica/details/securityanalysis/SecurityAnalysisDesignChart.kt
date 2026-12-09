package design.monica.details.securityanalysis

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import design.monica.details.R
import kotlin.math.max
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
 * Signature animated visualization: "Kinetic Flow-Spectrum Distribution"
 *
 * Three synchronized geometric layers rendered cleanly inside a single Canvas (`analysis_chart`):
 * 1. Four vertical sculpted capsule columns scaled to each tier's share relative to the peak tier.
 * 2. Translucent cubic Bezier flow ribbons linking each column down into its exact horizontal slice.
 * 3. A 100% proportional segmented composition bar with smooth inter-segment gaps and pill ends.
 *
 * Motion contract:
 * - On initial entry (when `motionEnabled`), columns bloom with a delicate 4-step wave while the
 *   proportional bar unfurls to 100% and settles within ~760ms.
 * - On count changes (scope switch or refresh), shares and heights interpolate directly from the
 *   previous distribution to the new distribution using an overdamped-friendly spring without
 *   overshooting below 0 or replaying entry from zero.
 * - When `motionEnabled` is false, all transitions snap immediately to exact final geometry.
 */
@Composable
internal fun KineticStrengthSpectrumGraphic(
    strength: AnalysisStrength,
    selectedTier: StrengthTier?,
    motionEnabled: Boolean,
    onTierTapped: (StrengthTier) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalAnalysisStrengthPalette.current
    val colorScheme = MaterialTheme.colorScheme
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    val total = strength.total
    val counts = remember(strength) {
        intArrayOf(strength.weak, strength.medium, strength.strong, strength.veryStrong)
    }
    val peakCount = remember(strength) {
        max(1, max(max(strength.weak, strength.medium), max(strength.strong, strength.veryStrong)))
    }

    val targetShares = remember(strength) {
        if (total <= 0) floatArrayOf(0f, 0f, 0f, 0f)
        else floatArrayOf(
            strength.weak.toFloat() / total,
            strength.medium.toFloat() / total,
            strength.strong.toFloat() / total,
            strength.veryStrong.toFloat() / total,
        )
    }
    val targetPeaks = remember(strength) {
        if (total <= 0) floatArrayOf(0f, 0f, 0f, 0f)
        else floatArrayOf(
            strength.weak.toFloat() / peakCount,
            strength.medium.toFloat() / peakCount,
            strength.strong.toFloat() / peakCount,
            strength.veryStrong.toFloat() / peakCount,
        )
    }

    val entryProgress = remember { Animatable(if (motionEnabled && total > 0) 0f else 1f) }
    LaunchedEffect(motionEnabled, total > 0) {
        if (!motionEnabled) {
            entryProgress.snapTo(1f)
        } else if (total > 0 && entryProgress.value < 1f) {
            entryProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = 760,
                    easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f),
                ),
            )
        }
    }

    val shareSpec = if (motionEnabled) {
        spring<Float>(
            dampingRatio = 0.86f,
            stiffness = 220f,
            visibilityThreshold = 0.0005f,
        )
    } else {
        snap()
    }
    val focusSpec = if (motionEnabled) {
        spring<Float>(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        )
    } else {
        snap()
    }

    val s0 by animateFloatAsState(targetShares[0], shareSpec, label = "shareWeak")
    val s1 by animateFloatAsState(targetShares[1], shareSpec, label = "shareMedium")
    val s2 by animateFloatAsState(targetShares[2], shareSpec, label = "shareStrong")
    val s3 by animateFloatAsState(targetShares[3], shareSpec, label = "shareVeryStrong")

    val p0 by animateFloatAsState(targetPeaks[0], shareSpec, label = "peakWeak")
    val p1 by animateFloatAsState(targetPeaks[1], shareSpec, label = "peakMedium")
    val p2 by animateFloatAsState(targetPeaks[2], shareSpec, label = "peakStrong")
    val p3 by animateFloatAsState(targetPeaks[3], shareSpec, label = "peakVeryStrong")

    val f0 by animateFloatAsState(
        targetValue = focusWeight(selectedTier, StrengthTier.WEAK),
        animationSpec = focusSpec,
        label = "focusWeak",
    )
    val f1 by animateFloatAsState(
        targetValue = focusWeight(selectedTier, StrengthTier.MEDIUM),
        animationSpec = focusSpec,
        label = "focusMedium",
    )
    val f2 by animateFloatAsState(
        targetValue = focusWeight(selectedTier, StrengthTier.STRONG),
        animationSpec = focusSpec,
        label = "focusStrong",
    )
    val f3 by animateFloatAsState(
        targetValue = focusWeight(selectedTier, StrengthTier.VERY_STRONG),
        animationSpec = focusSpec,
        label = "focusVeryStrong",
    )

    val chartDescription = stringResource(
        R.string.sec_design_chart_description,
        strength.weak,
        strength.medium,
        strength.strong,
        strength.veryStrong,
    )

    val tierAccents = remember(palette) {
        listOf(
            palette.weak.accent,
            palette.medium.accent,
            palette.strong.accent,
            palette.veryStrong.accent,
        )
    }
    val trackColor = palette.trackSurface
    val railColor = palette.nestedSurface
    val baselineColor = colorScheme.outlineVariant.copy(alpha = 0.45f)
    val zeroDotColor = colorScheme.outlineVariant.copy(alpha = 0.72f)
    val highlightSheen = Color.White.copy(alpha = 0.24f)

    val animatedShares = floatArrayOf(
        s0.coerceAtLeast(0f),
        s1.coerceAtLeast(0f),
        s2.coerceAtLeast(0f),
        s3.coerceAtLeast(0f),
    )
    val animatedPeaks = floatArrayOf(
        p0.coerceIn(0f, 1f),
        p1.coerceIn(0f, 1f),
        p2.coerceIn(0f, 1f),
        p3.coerceIn(0f, 1f),
    )
    val focusWeights = floatArrayOf(f0, f1, f2, f3)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(126.dp)
            .testTag("analysis_chart")
            .semantics { contentDescription = chartDescription }
            .pointerInput(isRtl, total, targetShares) {
                detectTapGestures { offset ->
                    val width = size.width.toFloat().coerceAtLeast(1f)
                    val height = size.height.toFloat().coerceAtLeast(1f)
                    val normalizedX = if (isRtl) (1f - offset.x / width) else (offset.x / width)
                    val barStartY = height * 0.72f
                    val tappedIndex = if (offset.y >= barStartY && total > 0) {
                        var cursor = 0f
                        var matched = 0
                        for (i in 0..3) {
                            cursor += targetShares[i]
                            if (normalizedX <= cursor || i == 3) {
                                matched = i
                                break
                            }
                        }
                        matched
                    } else {
                        (normalizedX * 4f).toInt().coerceIn(0, 3)
                    }
                    onTierTapped(StrengthTier.entries[tappedIndex])
                }
            },
    ) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val entry = entryProgress.value.coerceIn(0f, 1f)
        val topPad = 6.dp.toPx()
        val columnZoneHeight = 68.dp.toPx()
        val columnBottomY = topPad + columnZoneHeight
        val bridgeHeight = 24.dp.toPx()
        val barTopY = columnBottomY + bridgeHeight
        val barHeight = (h - barTopY - 4.dp.toPx()).coerceAtLeast(16.dp.toPx())
        val barRadius = barHeight / 2f

        val slotWidth = w / 4f
        val baseColumnWidth = (slotWidth * 0.44f).coerceIn(22.dp.toPx(), 46.dp.toPx())
        val maxColRadius = baseColumnWidth / 2f
        val minActiveColHeight = 12.dp.toPx()
        val restingDotHeight = 5.dp.toPx()

        // Normalize animated shares cleanly so bar never exceeds 100% during spring transitions.
        val rawShareSum = animatedShares[0] + animatedShares[1] + animatedShares[2] + animatedShares[3]
        val normalizedShares = FloatArray(4) { i ->
            if (rawShareSum > 1f) animatedShares[i] / rawShareSum else animatedShares[i]
        }

        // Compute horizontal segment ranges [start, end] in LTR coordinates, then map for RTL.
        val fullGap = 3.dp.toPx()
        val segStarts = FloatArray(4)
        val segEnds = FloatArray(4)
        val barSweepWidth = w * entry
        fun suffixShareSum(fromIndex: Int): Float {
            var acc = 0f
            for (k in fromIndex..3) acc += normalizedShares[k]
            return acc
        }
        var activeGapTotal = 0f
        for (i in 0..2) {
            val leftPresent = (normalizedShares[i] / 0.025f).coerceIn(0f, 1f)
            val rightPresent = (suffixShareSum(i + 1) / 0.025f).coerceIn(0f, 1f)
            activeGapTotal += fullGap * leftPresent * rightPresent
        }
        val usableBarWidth = (barSweepWidth - activeGapTotal).coerceAtLeast(0f)

        var cursorX = 0f
        for (i in 0..3) {
            val share = normalizedShares[i]
            val segW = usableBarWidth * share
            segStarts[i] = cursorX
            segEnds[i] = cursorX + segW
            if (i < 3) {
                val leftPresent = (share / 0.025f).coerceIn(0f, 1f)
                val rightPresent = (suffixShareSum(i + 1) / 0.025f).coerceIn(0f, 1f)
                cursorX = segEnds[i] + fullGap * leftPresent * rightPresent
            } else {
                cursorX = segEnds[i]
            }
        }

        fun mapX(ltrX: Float): Float = if (isRtl) w - ltrX else ltrX

        // Subtle baseline rule under the 4 columns
        drawLine(
            color = baselineColor,
            start = Offset(6.dp.toPx(), columnBottomY),
            end = Offset(w - 6.dp.toPx(), columnBottomY),
            strokeWidth = 1.dp.toPx(),
        )

        // Precompute each column's footprint so flow ribbons and columns stay geometrically locked.
        val colLefts = FloatArray(4)
        val colRights = FloatArray(4)
        val colHeights = FloatArray(4)
        val colAlphas = FloatArray(4)
        val colPresences = FloatArray(4)

        for (i in 0..3) {
            val slotCenterLtr = slotWidth * (i + 0.5f)
            // Delicate staggered bloom per tier on initial entry (all settle at entry == 1f)
            val staggerStart = i * 0.07f
            val localEntry = ((entry - staggerStart) / (1f - staggerStart)).coerceIn(0f, 1f)
            val easedEntry = 1f - (1f - localEntry) * (1f - localEntry) * (1f - localEntry)

            val focus = focusWeights[i]
            val share = normalizedShares[i]
            val peak = animatedPeaks[i]

            // Continuous presence factor so collapsing to 0 has zero visual step or pop
            val presence = if (counts[i] > 0) {
                max(share / 0.015f, peak / 0.02f).coerceIn(0f, 1f)
            } else {
                (share / 0.015f).coerceIn(0f, 1f)
            }
            colPresences[i] = presence

            // Subtle width breathing tied to proportional share + selection focus
            val widthScale = 0.88f + 0.22f * share + 0.07f * (focus - 0.5f).coerceAtLeast(0f)
            val colW = (baseColumnWidth * widthScale).coerceAtMost(slotWidth * 0.68f)
            val centerX = mapX(slotCenterLtr)
            colLefts[i] = centerX - colW / 2f
            colRights[i] = centerX + colW / 2f

            val baseFloor = restingDotHeight + (minActiveColHeight - restingDotHeight) * presence
            val targetH = (baseFloor + (columnZoneHeight - minActiveColHeight) * peak) * easedEntry
            colHeights[i] = targetH.coerceIn(0f, columnZoneHeight)
            colAlphas[i] = if (selectedTier == null) 1f else (0.34f + 0.66f * focus)
        }

        // Layer 1: Translucent cubic Bezier flow ribbons connecting columns -> proportional bar segments
        for (i in 0..3) {
            val share = normalizedShares[i]
            val segWidth = segEnds[i] - segStarts[i]
            if (share <= 0.0008f || segWidth <= 0.5f) continue

            val topL = colLefts[i]
            val topR = colRights[i]
            val mappedSegStart = mapX(segStarts[i])
            val mappedSegEnd = mapX(segEnds[i])
            val botL = minOf(mappedSegStart, mappedSegEnd)
            val botR = maxOf(mappedSegStart, mappedSegEnd)

            val ribbonPresence = (share / 0.02f).coerceIn(0f, 1f) * entry
            val ribbonAlpha = when {
                selectedTier == null -> 0.17f * ribbonPresence
                selectedTier.index == i -> 0.36f * ribbonPresence
                else -> 0.06f * ribbonPresence
            }

            val ctrlY1 = columnBottomY + bridgeHeight * 0.52f
            val ctrlY2 = barTopY - bridgeHeight * 0.45f

            val path = Path().apply {
                moveTo(topL, columnBottomY)
                cubicTo(topL, ctrlY1, botL, ctrlY2, botL, barTopY + 1.dp.toPx())
                lineTo(botR, barTopY + 1.dp.toPx())
                cubicTo(botR, ctrlY2, topR, ctrlY1, topR, columnBottomY)
                close()
            }
            drawPath(
                path = path,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        tierAccents[i].copy(alpha = ribbonAlpha * 1.15f),
                        tierAccents[i].copy(alpha = ribbonAlpha * 0.65f),
                    ),
                    startY = columnBottomY,
                    endY = barTopY,
                ),
            )
        }

        // Layer 2: Column background rails and sculpted vertical capsules
        for (i in 0..3) {
            val colL = colLefts[i]
            val colR = colRights[i]
            val colW = colR - colL
            val radius = (colW / 2f).coerceAtMost(maxColRadius)

            // Quiet tonal ceiling rail
            drawRoundRect(
                color = railColor,
                topLeft = Offset(colL, topPad),
                size = Size(colW, columnZoneHeight),
                cornerRadius = CornerRadius(radius, radius),
            )

            val fillH = colHeights[i]
            val presence = colPresences[i]
            if (fillH > 0.5f) {
                val fillTop = columnBottomY - fillH
                val fillColor = lerp(zeroDotColor, tierAccents[i], presence).copy(alpha = colAlphas[i])
                val capRadius = (minOf(colW, fillH) / 2f).coerceAtMost(radius)
                drawRoundRect(
                    color = fillColor,
                    topLeft = Offset(colL, fillTop),
                    size = Size(colW, fillH),
                    cornerRadius = CornerRadius(capRadius, capRadius),
                )

                // Subtle top luminance highlight on active capsules for tactile depth
                if (presence > 0.2f && fillH > 14.dp.toPx()) {
                    val inset = 3.dp.toPx()
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                highlightSheen.copy(alpha = 0.24f * colAlphas[i] * presence),
                                Color.Transparent,
                            ),
                            startY = fillTop + inset,
                            endY = fillTop + fillH * 0.55f,
                        ),
                        topLeft = Offset(colL + inset, fillTop + inset),
                        size = Size((colW - inset * 2f).coerceAtLeast(0f), fillH * 0.5f),
                        cornerRadius = CornerRadius(capRadius, capRadius),
                    )
                }

                // Focus halo ring when this tier is interactively selected
                if (selectedTier?.index == i) {
                    val haloPad = 3.dp.toPx()
                    drawRoundRect(
                        color = tierAccents[i].copy(alpha = 0.55f),
                        topLeft = Offset(colL - haloPad, fillTop - haloPad),
                        size = Size(colW + haloPad * 2f, fillH + haloPad * 2f),
                        cornerRadius = CornerRadius(capRadius + haloPad, capRadius + haloPad),
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }
            }
        }

        // Layer 3: Unified 100% proportional segmented composition bar
        drawRoundRect(
            color = trackColor,
            topLeft = Offset(0f, barTopY),
            size = Size(w, barHeight),
            cornerRadius = CornerRadius(barRadius, barRadius),
        )

        val firstVisible = (0..3).firstOrNull { (segEnds[it] - segStarts[it]) > 0.5f }
        val lastVisible = (3 downTo 0).firstOrNull { (segEnds[it] - segStarts[it]) > 0.5f }
        val innerCorner = 4.dp.toPx()

        for (i in 0..3) {
            val segW = segEnds[i] - segStarts[i]
            if (segW <= 0.5f) continue

            val mappedA = mapX(segStarts[i])
            val mappedB = mapX(segEnds[i])
            val leftX = minOf(mappedA, mappedB)
            val rightX = maxOf(mappedA, mappedB)

            val isLeadingEdge = if (isRtl) i == lastVisible else i == firstVisible
            val isTrailingEdge = if (isRtl) i == firstVisible else i == lastVisible
            val leftRadius = if (isLeadingEdge) barRadius else innerCorner
            val rightRadius = if (isTrailingEdge) barRadius else innerCorner

            val segPath = Path().apply {
                addRoundRect(
                    RoundRect(
                        rect = Rect(leftX, barTopY, rightX, barTopY + barHeight),
                        topLeft = CornerRadius(leftRadius, leftRadius),
                        bottomLeft = CornerRadius(leftRadius, leftRadius),
                        topRight = CornerRadius(rightRadius, rightRadius),
                        bottomRight = CornerRadius(rightRadius, rightRadius),
                    ),
                )
            }
            drawPath(
                path = segPath,
                color = tierAccents[i].copy(alpha = colAlphas[i]),
            )
        }
    }
}

private fun focusWeight(selected: StrengthTier?, tier: StrengthTier): Float = when {
    selected == null -> 0.5f
    selected == tier -> 1f
    else -> 0f
}

/**
 * Interactive 4-tier strength breakdown tiles paired directly underneath the spectrum chart.
 * Uses a responsive 2x2 grid that collapses to 1 column on ultra-narrow screens.
 */
@Composable
internal fun StrengthBreakdownGrid(
    strength: AnalysisStrength,
    selectedTier: StrengthTier?,
    motionEnabled: Boolean,
    onTierSelected: (StrengthTier) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val useSingleColumn = maxWidth < 248.dp
        if (useSingleColumn) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StrengthTier.entries.forEach { tier ->
                    StrengthStatTile(
                        tier = tier,
                        count = strength.countFor(tier),
                        total = strength.total,
                        selected = selectedTier == tier,
                        dimmed = selectedTier != null && selectedTier != tier,
                        motionEnabled = motionEnabled,
                        onClick = { onTierSelected(tier) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StrengthStatTile(
                        tier = StrengthTier.WEAK,
                        count = strength.weak,
                        total = strength.total,
                        selected = selectedTier == StrengthTier.WEAK,
                        dimmed = selectedTier != null && selectedTier != StrengthTier.WEAK,
                        motionEnabled = motionEnabled,
                        onClick = { onTierSelected(StrengthTier.WEAK) },
                        modifier = Modifier.weight(1f),
                    )
                    StrengthStatTile(
                        tier = StrengthTier.MEDIUM,
                        count = strength.medium,
                        total = strength.total,
                        selected = selectedTier == StrengthTier.MEDIUM,
                        dimmed = selectedTier != null && selectedTier != StrengthTier.MEDIUM,
                        motionEnabled = motionEnabled,
                        onClick = { onTierSelected(StrengthTier.MEDIUM) },
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StrengthStatTile(
                        tier = StrengthTier.STRONG,
                        count = strength.strong,
                        total = strength.total,
                        selected = selectedTier == StrengthTier.STRONG,
                        dimmed = selectedTier != null && selectedTier != StrengthTier.STRONG,
                        motionEnabled = motionEnabled,
                        onClick = { onTierSelected(StrengthTier.STRONG) },
                        modifier = Modifier.weight(1f),
                    )
                    StrengthStatTile(
                        tier = StrengthTier.VERY_STRONG,
                        count = strength.veryStrong,
                        total = strength.total,
                        selected = selectedTier == StrengthTier.VERY_STRONG,
                        dimmed = selectedTier != null && selectedTier != StrengthTier.VERY_STRONG,
                        motionEnabled = motionEnabled,
                        onClick = { onTierSelected(StrengthTier.VERY_STRONG) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun StrengthStatTile(
    tier: StrengthTier,
    count: Int,
    total: Int,
    selected: Boolean,
    dimmed: Boolean,
    motionEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalAnalysisStrengthPalette.current
    val tierColor = palette.colorFor(tier)
    val colorScheme = MaterialTheme.colorScheme
    val colorSpec = if (motionEnabled) tween<Color>(durationMillis = 220) else snap()

    val containerColor by animateColorAsState(
        targetValue = when {
            selected -> tierColor.container
            else -> palette.nestedSurface
        },
        animationSpec = colorSpec,
        label = "tierTileBg",
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            selected -> tierColor.accent.copy(alpha = 0.7f)
            else -> colorScheme.outlineVariant.copy(alpha = 0.35f)
        },
        animationSpec = colorSpec,
        label = "tierTileBorder",
    )
    val contentAlpha = if (dimmed) 0.56f else 1f
    val percentText = formatStrengthPercent(count, total)
    val labelText = stringResource(tier.labelRes)

    Surface(
        selected = selected,
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
        modifier = modifier
            .testTag(tier.testTag)
            .semantics {
                contentDescription = "$labelText $count ($percentText)"
            },
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .background(
                            color = if (count > 0) tierColor.accent.copy(alpha = contentAlpha)
                            else colorScheme.outlineVariant,
                            shape = CircleShape,
                        ),
                )
                Text(
                    text = labelText,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) tierColor.onContainer else colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.Bold,
                    ),
                    color = if (selected) tierColor.onContainer else colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = percentText,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) tierColor.onContainer.copy(alpha = 0.82f)
                        else colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}
