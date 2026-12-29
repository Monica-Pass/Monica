package takagi.ru.monica.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.ui.password.design.GroupGlyph
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import takagi.ru.monica.ui.haptic.hapticClick

internal val ColorScheme.folderCardColor: Color
    get() = if (surfaceContainerHighest.luminance() > surfaceContainerLowest.luminance()) {
        surfaceContainerHighest
    } else {
        surfaceContainerLowest
    }

internal fun <T> LazyListScope.folderTree(
    visible: List<TreeEntry<T>>, searching: Boolean,
    row: @Composable (TreeEntry<T>, Boolean, Boolean, Modifier) -> Unit,
) {
    itemsIndexed(visible, key = { _, entry -> entry.key }) { index, entry ->
        val level = entry.rails.size
        val first = (!searching && level == 0) || visible.getOrNull(index - 1)?.rails?.size != level
        val last = (!searching && level == 0) || visible.getOrNull(index + 1)?.rails?.size != level
        val motion = if (localExpressiveMotionEnabled()) Modifier.animateItem() else Modifier
        val spacing = if (!searching && level == 0 && index > 0) 5.dp else 0.dp
        row(entry, first, last, motion.padding(top = spacing))
    }
}

@Composable
internal fun FolderTreeRow(
    entry: TreeEntry<*>, first: Boolean, last: Boolean, modifier: Modifier,
    icon: ImageVector, selected: Boolean, onClick: () -> Unit,
    multiSelect: Boolean = false, enabled: Boolean = true, databaseId: Long? = null,
) {
    val colors = MaterialTheme.colorScheme
    val rails = entry.rails
    val top = if (first) 23.dp else 5.dp
    val bottom = if (last) 23.dp else 5.dp
    val animate = localExpressiveMotionEnabled()
    val fill by animateColorAsState(
        if (selected) colors.primaryContainer else colors.folderCardColor,
        animationSpec = if (animate) spring() else snap(), label = "folderFill",
    )
    val pick = hapticClick(onClick)
    val select = if (multiSelect) Modifier.toggleable(selected, enabled, Role.Checkbox) { pick() }
        else Modifier.selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = pick)
    Box(modifier.fillMaxWidth().drawBehind {
        val step = 23.dp.toPx()
        val stroke = 1.6.dp.toPx()
        val direction = if (layoutDirection == LayoutDirection.Rtl) -1f else 1f
        val start = if (direction < 0) size.width else 0f
        val mid = size.height / 2
        val radius = 8.dp.toPx()
        rails.forEachIndexed { index, continues ->
            val x = start + direction * (index * step + 12.dp.toPx())
            if (continues) drawLine(colors.outlineVariant, Offset(x, -3.dp.toPx()), Offset(x, size.height), stroke)
            if (index == rails.lastIndex) {
                val branch = Path().apply {
                    moveTo(x, -3.dp.toPx())
                    lineTo(x, mid - radius)
                    quadraticTo(x, mid, x + direction * radius, mid)
                    lineTo(start + direction * rails.size * step, mid)
                }
                drawPath(branch, if (selected) colors.primary else colors.outlineVariant, style = Stroke(stroke))
            }
        }
    }.padding(start = (rails.size * 23).dp)) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(top, top, bottom, bottom))
            .background(fill).then(select).heightIn(min = 54.dp).padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).background(if (selected) colors.primary else colors.primaryContainer,
                RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                val group = entry.address.group
                val tint = if (selected) colors.onPrimary else colors.onPrimaryContainer
                CompositionLocalProvider(LocalContentColor provides tint) {
                    if (databaseId != null && group != null) {
                        GroupGlyph(databaseId, group.uuid, group.path, Modifier.size(19.dp), open = entry.expanded == true)
                    } else {
                        Icon(icon, null, Modifier.size(19.dp))
                    }
                }
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 6.dp)) {
                Text(entry.address.title, style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (selected || rails.isEmpty()) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) colors.onPrimaryContainer else colors.onSurface)
                entry.subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant) }
            }
            if (multiSelect) Checkbox(selected, null, enabled = enabled, modifier = Modifier.size(24.dp))
            else if (selected) Icon(Icons.Rounded.CheckCircle, null,
                Modifier.padding(end = if (entry.expanded == null) 10.dp else 0.dp).size(23.dp), tint = colors.primary)
            entry.expanded?.let { expanded ->
                val sign = if (androidx.compose.ui.platform.LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
                val angle by animateFloatAsState(if (expanded) sign * 90f else 0f,
                    animationSpec = if (animate) spring() else snap(), label = "folderArrow")
                IconButton(onClick = hapticClick(entry.toggle)) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        stringResource(if (expanded) R.string.collapse else R.string.expand) + " " + entry.address.title,
                        Modifier.size(28.dp).background(colors.surfaceContainerHigh, CircleShape).padding(4.dp).rotate(angle),
                        tint = colors.onSurfaceVariant)
                }
            } ?: Spacer(Modifier.width(10.dp))
        }
    }
}
