package design.monica.details.securityanalysis

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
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
    if (count <= 0 || total <= 0) return stringResource(R.string.sec_design_strength_percent, 0)
    val pct = (count.toFloat() * 100f) / total.toFloat()
    return if (pct < 1f) {
        stringResource(R.string.sec_design_strength_less_than_one)
    } else {
        stringResource(R.string.sec_design_strength_percent, pct.roundToInt())
    }
}

@Composable
internal fun SecurityStrengthDistribution(
    strength: AnalysisStrength,
    selectedTier: StrengthTier?,
    motionEnabled: Boolean,
    onTierSelected: (StrengthTier) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth().testTag("analysis_chart")) {
        val fontScale = LocalDensity.current.fontScale
        val grid = maxWidth >= (228f + 92f * (fontScale - 1f).coerceAtLeast(0f)).dp
        val rows = StrengthTier.entries.chunked(if (grid) 2 else 1)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            rows.forEachIndexed { rowIndex, tiers ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    tiers.forEachIndexed { columnIndex, tier ->
                        StrengthDistributionCell(
                            tier = tier,
                            count = strength.countFor(tier),
                            total = strength.total,
                            active = selectedTier == tier,
                            motionEnabled = motionEnabled,
                            stackedLabel = grid,
                            atTop = rowIndex == 0,
                            atBottom = rowIndex == rows.lastIndex,
                            atStart = columnIndex == 0,
                            atEnd = columnIndex == tiers.lastIndex,
                            onClick = { onTierSelected(tier) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

private data class StrengthReading(val count: String, val percent: String)

@Composable
private fun StrengthDistributionCell(
    tier: StrengthTier,
    count: Int,
    total: Int,
    active: Boolean,
    motionEnabled: Boolean,
    stackedLabel: Boolean,
    atTop: Boolean,
    atBottom: Boolean,
    atStart: Boolean,
    atEnd: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val tone = LocalAnalysisStrengthPalette.current.colorFor(tier)
    val tintSpec = if (motionEnabled) tween<Color>(durationMillis = 170) else snap()
    val tileTone by animateColorAsState(
        targetValue = if (active) tone.container else scheme.surfaceContainerLow,
        animationSpec = tintSpec,
        label = "strengthCellSurface",
    )
    val innerCorner by animateDpAsState(
        targetValue = if (active) 13.dp else 4.dp,
        animationSpec = if (motionEnabled) tween(durationMillis = 190) else snap(),
        label = "strengthCellCorner",
    )
    val label = stringResource(tier.labelRes)
    val reading = StrengthReading(count.toString(), formatStrengthPercent(count, total))
    val labelColor = if (active) tone.onContainer else scheme.onSurface
    val secondaryColor = if (active) tone.onContainer else scheme.onSurfaceVariant
    val signal = if (count == 0 && !active) scheme.outlineVariant else tone.accent

    Surface(
        selected = active,
        onClick = onClick,
        shape = RoundedCornerShape(
            topStart = if (atTop && atStart) 16.dp else innerCorner,
            topEnd = if (atTop && atEnd) 16.dp else innerCorner,
            bottomStart = if (atBottom && atStart) 16.dp else innerCorner,
            bottomEnd = if (atBottom && atEnd) 16.dp else innerCorner,
        ),
        color = tileTone,
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag(tier.testTag)
            .semantics(mergeDescendants = true) {
                selected = active
                toggleableState = ToggleableState(active)
                contentDescription = "$label %s (%s)".format(reading.count, reading.percent)
            },
    ) {
        val mark: @Composable () -> Unit = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(8.dp).background(signal, CircleShape))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = labelColor,
                )
            }
        }
        val values: @Composable (Modifier) -> Unit = { readingModifier ->
            Box(modifier = readingModifier) {
                if (motionEnabled) {
                    Crossfade(
                        targetState = reading,
                        animationSpec = tween(durationMillis = 160),
                        label = "strengthReading",
                    ) { value ->
                        StrengthNumbers(value, labelColor, secondaryColor)
                    }
                } else {
                    StrengthNumbers(reading, labelColor, secondaryColor)
                }
            }
        }
        val padding = Modifier
            .fillMaxWidth()
            .clearAndSetSemantics {}
            .padding(horizontal = 12.dp, vertical = 7.dp)
        if (stackedLabel) {
            Column(padding, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                mark()
                values(Modifier.fillMaxWidth())
            }
        } else {
            Row(
                modifier = padding,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.weight(1f)) { mark() }
                values(Modifier)
            }
        }
    }
}

@Composable
private fun StrengthNumbers(reading: StrengthReading, countColor: Color, percentColor: Color) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = reading.count,
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
            ),
            color = countColor,
            maxLines = 1,
            softWrap = false,
        )
        Text(
            text = reading.percent,
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            color = percentColor,
            maxLines = 1,
            softWrap = false,
        )
    }
}
