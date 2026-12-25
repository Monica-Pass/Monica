@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package takagi.ru.monica.ui.password

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.res.stringResource
import takagi.ru.monica.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import java.util.Locale

private const val MAX_COLLAPSED_TAGS = 2
private val TAG_SHAPE = RoundedCornerShape(8.dp)

@Immutable
internal data class SoftTone(
    val container: Color,
    val content: Color,
)

private val LIGHT_SOFT_TONES = listOf(
    SoftTone(Color(0xFFFCE4EC), Color(0xFF8C2D4F)), // Rose
    SoftTone(Color(0xFFFFE8D8), Color(0xFF8A421C)), // Peach
    SoftTone(Color(0xFFFFF0C6), Color(0xFF735100)), // Amber
    SoftTone(Color(0xFFDDF3E4), Color(0xFF1F5D3A)), // Sage
    SoftTone(Color(0xFFD6F1EE), Color(0xFF155C57)), // Teal
    SoftTone(Color(0xFFD8ECFF), Color(0xFF1A527A)), // Sky
    SoftTone(Color(0xFFE0EAFF), Color(0xFF28488A)), // Cobalt
    SoftTone(Color(0xFFE6E2FF), Color(0xFF423A8C)), // Periwinkle
    SoftTone(Color(0xFFF0E1FF), Color(0xFF60328A)), // Lavender
    SoftTone(Color(0xFFF9DFF0), Color(0xFF7D2E64)), // Plum
)

private val DARK_SOFT_TONES = listOf(
    SoftTone(Color(0xFF4B2634), Color(0xFFFFC2D4)), // Rose
    SoftTone(Color(0xFF4C301F), Color(0xFFFFCBA8)), // Peach
    SoftTone(Color(0xFF463718), Color(0xFFFCE09B)), // Amber
    SoftTone(Color(0xFF1F3D2C), Color(0xFFAEE8C2)), // Sage
    SoftTone(Color(0xFF1B3B39), Color(0xFFA2E6DF)), // Teal
    SoftTone(Color(0xFF1E374C), Color(0xFFB0DAFF)), // Sky
    SoftTone(Color(0xFF243353), Color(0xFFBDD0FF)), // Cobalt
    SoftTone(Color(0xFF312C53), Color(0xFFCCC4FF)), // Periwinkle
    SoftTone(Color(0xFF3F2A53), Color(0xFFE0C4FF)), // Lavender
    SoftTone(Color(0xFF4A2740), Color(0xFFF7BEE2)), // Plum
)

@Composable
internal fun PasswordTagStrip(tags: List<String>) {
    var expanded by remember(tags) { mutableStateOf(false) }
    PasswordTagStrip(
        tags = tags,
        expanded = expanded,
        onExpandedChange = { expanded = it },
    )
}

@Composable
internal fun PasswordTagStrip(
    tags: List<String>,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
) {
    val cleanTags = remember(tags) { tags.map { it.trim() }.filter { it.isNotEmpty() } }
    if (cleanTags.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < 0.5f
    if (expanded) {
        ExpandedTagFlow(cleanTags, colors, dark, onCollapse = if (cleanTags.size > 1) ({ onExpandedChange(false) }) else null)
    } else {
        CollapsedTagStrip(cleanTags, MAX_COLLAPSED_TAGS, colors, dark) { onExpandedChange(true) }
    }
}

@Composable
internal fun PasswordTagFlow(tags: List<String>) {
    val colors = MaterialTheme.colorScheme
    ExpandedTagFlow(tags, colors, colors.surface.luminance() < 0.5f)
}

@Composable
private fun ExpandedTagFlow(
    tags: List<String>,
    colorScheme: ColorScheme,
    isDark: Boolean,
    onCollapse: (() -> Unit)? = null,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        tags.forEach { tag ->
            SoftTagPill(
                name = tag,
                detail = onCollapse == null,
                colorScheme = colorScheme,
                isDark = isDark,
            )
        }
        if (onCollapse != null) {
            CollapseTagsPill(onClick = onCollapse)
        }
    }
}

@Composable
private fun CollapsedTagStrip(
    tags: List<String>,
    maxVisible: Int,
    colorScheme: ColorScheme,
    isDark: Boolean,
    onExpand: () -> Unit,
) {
    SubcomposeLayout(modifier = Modifier.fillMaxWidth()) { constraints ->
        val gapPx = 6.dp.roundToPx()
        val maxWidth = constraints.maxWidth
        val relaxed = constraints.copy(minWidth = 0, minHeight = 0)
        val candidateCount = minOf(tags.size, maxVisible)
        val tagConstraints = if (maxWidth == Constraints.Infinity) {
            relaxed
        } else {
            relaxed.copy(maxWidth = maxWidth)
        }

        val candidatePlaceables = List(candidateCount) { index ->
            subcompose("tag_$index") {
                SoftTagPill(
                    name = tags[index],
                    colorScheme = colorScheme,
                    isDark = isDark,
                )
            }.first().measure(tagConstraints)
        }

        val chosen = mutableListOf<Placeable>()

        if (maxWidth == Constraints.Infinity) {
            chosen.addAll(candidatePlaceables)
            if (tags.size > maxVisible) {
                val hidden = tags.size - maxVisible
                val badge = subcompose("overflow_$hidden") {
                    OverflowCountPill(count = hidden, onClick = onExpand)
                }.first().measure(relaxed)
                chosen.add(badge)
            }
        } else {
            val allCandidateWidth = candidatePlaceables.sumOf { it.width } +
                ((candidatePlaceables.size - 1).coerceAtLeast(0) * gapPx)
            if (tags.size == 1 || (tags.size <= maxVisible && allCandidateWidth <= maxWidth)) {
                chosen.addAll(candidatePlaceables)
            } else {
                val maxShownWithBadge = minOf(tags.size - 1, maxVisible)
                var placed = false
                var lastBadge: Placeable? = null

                for (shown in maxShownWithBadge downTo 1) {
                    val hidden = tags.size - shown
                    val badge = subcompose("overflow_$hidden") {
                        OverflowCountPill(count = hidden, onClick = onExpand)
                    }.first().measure(relaxed)
                    lastBadge = badge

                    val tagsWidth = (0 until shown).sumOf { candidatePlaceables[it].width } +
                        ((shown - 1).coerceAtLeast(0) * gapPx)
                    if (tagsWidth + gapPx + badge.width <= maxWidth) {
                        for (i in 0 until shown) chosen.add(candidatePlaceables[i])
                        chosen.add(badge)
                        placed = true
                        break
                    }
                }

                if (!placed) {
                    val badge = lastBadge ?: subcompose("overflow_fallback") {
                        OverflowCountPill(count = tags.size - 1, onClick = onExpand)
                    }.first().measure(relaxed)
                    val clampedWidth = (maxWidth - gapPx - badge.width).coerceAtLeast(0)
                    val clampedFirst = subcompose("tag_0_clamped") {
                        SoftTagPill(
                            name = tags[0],
                            colorScheme = colorScheme,
                            isDark = isDark,
                        )
                    }.first().measure(relaxed.copy(maxWidth = clampedWidth))
                    chosen.add(clampedFirst)
                    chosen.add(badge)
                }
            }
        }

        val rowHeight = chosen.maxOfOrNull { it.height } ?: 0
        val rowWidth = if (maxWidth == Constraints.Infinity) {
            chosen.sumOf { it.width } + ((chosen.size - 1).coerceAtLeast(0) * gapPx)
        } else {
            maxWidth
        }

        layout(rowWidth, rowHeight) {
            var x = 0
            chosen.forEach { placeable ->
                val y = (rowHeight - placeable.height) / 2
                placeable.placeRelative(x, y)
                x += placeable.width + gapPx
            }
        }
    }
}

@Composable
private fun SoftTagPill(
    name: String,
    detail: Boolean = false,
    colorScheme: ColorScheme,
    isDark: Boolean,
) {
    val tone = remember(name, colorScheme.surfaceContainer, colorScheme.surfaceContainerHigh, isDark) {
        stableSoftTone(name, colorScheme, isDark)
    }
    Surface(
        shape = TAG_SHAPE,
        color = tone.container,
        contentColor = tone.content,
    ) {
        Text(
            text = name,
            style = if (detail) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            maxLines = if (detail) Int.MAX_VALUE else 1,
            softWrap = detail,
            overflow = TextOverflow.Ellipsis,
            modifier = if (detail) Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                else Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun OverflowCountPill(
    count: Int,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.clip(TAG_SHAPE).clickable(onClick = onClick),
        shape = TAG_SHAPE,
        color = cs.surfaceContainerHighest,
        contentColor = cs.onSurfaceVariant,
    ) {
        Text(
            text = "\u2066+$count\u2069",
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun CollapseTagsPill(onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.clip(TAG_SHAPE).clickable(onClick = onClick),
        shape = TAG_SHAPE,
        color = cs.surfaceContainerHighest,
        contentColor = cs.onSurfaceVariant,
    ) {
        Box(
            modifier = Modifier.heightIn(min = 22.dp).padding(horizontal = 5.dp, vertical = 2.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowUp,
                contentDescription = stringResource(R.string.collapse),
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

internal fun stableSoftTone(
    name: String,
    colorScheme: ColorScheme,
    isDark: Boolean,
): SoftTone {
    val normalized = name.trim().lowercase(Locale.ROOT)
    val palette = if (isDark) DARK_SOFT_TONES else LIGHT_SOFT_TONES
    val raw = palette[(fnv1a32(normalized).toUInt() % palette.size.toUInt()).toInt()]
    val surfaceAnchor = if (isDark) colorScheme.surfaceContainerHigh else colorScheme.surfaceContainer
    return SoftTone(
        container = lerp(raw.container, surfaceAnchor, if (isDark) 0.16f else 0.14f),
        content = raw.content,
    )
}

internal fun SoftTone.toSelectedTone(isDark: Boolean): SoftTone = if (isDark) {
    SoftTone(
        container = lerp(content, container, 0.10f),
        content = lerp(container, Color.Black, 0.52f),
    )
} else {
    SoftTone(
        container = content,
        content = lerp(container, Color.White, 0.88f),
    )
}

private fun fnv1a32(value: String): Int {
    var hash = 0x811c9dc5.toInt()
    for (i in value.indices) {
        hash = hash xor value[i].code
        hash *= 0x01000193
    }
    return hash
}
