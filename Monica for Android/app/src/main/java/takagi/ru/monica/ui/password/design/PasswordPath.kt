package takagi.ru.monica.ui.password.design

import androidx.compose.animation.*
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import takagi.ru.monica.ui.haptic.hapticClick
import takagi.ru.monica.ui.PasswordQuickFolderBreadcrumb
import takagi.ru.monica.viewmodel.CategoryFilter
import takagi.ru.monica.R
import takagi.ru.monica.ui.accountsync.ApprovalMorphingPolygonShape
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled

internal const val PathMotionMillis = 360

private enum class Trail { Hidden, Storage, Menu, Full }

internal data class PathWidths(val parents: Dp, val current: Dp) {
    val total get() = parents + current
}

@Composable
internal fun measurePasswordPath(labels: List<String>): PathWidths {
    val measurer = rememberTextMeasurer()
    val typography = MaterialTheme.typography
    val density = LocalDensity.current
    fun linkWidth(label: String) = with(density) {
        val width = measurer.measure(label, typography.labelLarge, maxLines = 1).size.width.toDp()
        maxOf(48.dp, width + 16.dp)
    }
    val current = with(density) {
        measurer.measure(labels.last(), typography.titleSmall, maxLines = 1).size.width.toDp() + 48.dp
    }
    // Each separator uses 16dp, plus 8dp before the current folder. The overflow button uses 48dp.
    val parents = when (labels.size) {
        1 -> 0.dp
        2 -> linkWidth(labels.first()) + 24.dp
        3 -> linkWidth(labels.first()) + linkWidth(labels[1]) + 40.dp
        else -> linkWidth(labels.first()) + 88.dp
    }
    return PathWidths(parents, current)
}

@Composable
internal fun PasswordPath(
    groups: List<PasswordQuickFolderBreadcrumb>, widths: PathWidths, available: Dp, onNavigate: (PasswordQuickFolderBreadcrumb) -> Unit,
    onMenuChange: (Boolean) -> Unit, modifier: Modifier = Modifier,
) {
    val motion = LocalExpansionAnimationsEnabled.current
    val labels = groups.map { it.title }
    val trail = when {
        labels.size == 1 -> Trail.Hidden
        widths.total <= available -> Trail.Full
        available < 132.dp -> Trail.Hidden
        labels.size == 2 -> Trail.Storage
        else -> Trail.Menu
    }
    val showStorage = trail == Trail.Full && labels.size < 4 && widths.total + 24.dp <= available
    val targetWidth = when (trail) {
        Trail.Full -> widths.parents + if (showStorage) 24.dp else 0.dp
        Trail.Hidden -> 0.dp
        else -> 72.dp
    }
    val trailWidth by animateDpAsState(targetWidth, if (motion) tween(PathMotionMillis) else snap(), label = "trailWidth")
    val room = available - targetWidth
    val showIcon = room >= 72.dp && (room >= widths.current || room < widths.current - 24.dp)
    val folderWidth = minOf(available - targetWidth, widths.current - if (showIcon) 0.dp else 24.dp)
    val animatedWidth by animateDpAsState(folderWidth.coerceAtLeast(0.dp),
        if (motion) tween(PathMotionMillis) else snap(), label = "folderWidth")
    Row(modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        AnimatedContent(
            targetState = Triple(trail, groups.dropLast(1), showStorage),
            modifier = Modifier.width(trailWidth).clipToBounds().wrapContentWidth(Alignment.Start, unbounded = true),
            contentAlignment = Alignment.CenterStart,
            transitionSpec = {
                val enter = if (motion) fadeIn(tween(200, 90)) + scaleIn(tween(PathMotionMillis), initialScale = .78f) else EnterTransition.None
                val exit = if (motion) fadeOut(tween(150)) + scaleOut(tween(200), targetScale = .78f) else ExitTransition.None
                (enter togetherWith exit).using(null)
            }, label = "trail",
        ) { (mode, parents, storage) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                when (mode) {
                    Trail.Hidden -> Unit
                    Trail.Storage -> IconButton(onClick = { onNavigate(parents.first()) }) {
                        Icon(Icons.Rounded.Storage, parents.first().title, Modifier.size(20.dp))
                    }
                    Trail.Menu -> this@AnimatedContent.PathParents(parents, onNavigate, onMenuChange, motion)
                    Trail.Full -> {
                        PathLink(parents.first().title, storage) { onNavigate(parents.first()) }
                        if (parents.size > 1) {
                            PathSeparator()
                            if (parents.size == 2) PathLink(parents[1].title) { onNavigate(parents[1]) }
                            else this@AnimatedContent.PathParents(parents, onNavigate, onMenuChange, motion, first = 1)
                        }
                    }
                }
                if (mode != Trail.Hidden) PathSeparator()
            }
        }
        CurrentFolder(groups.last(), labels.size == 1, showIcon, trail != Trail.Full, motion, animatedWidth)
    }
}

@Composable
private fun PathLink(label: String, showStorage: Boolean = false, onClick: () -> Unit) {
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(50)).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        if (showStorage) Icon(Icons.Rounded.Storage, null, Modifier.size(18.dp), tint = tint)
        Text(label, color = tint, style = MaterialTheme.typography.labelLarge,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun CurrentFolder(group: PasswordQuickFolderBreadcrumb, atRoot: Boolean, showIcon: Boolean, folded: Boolean, motion: Boolean, width: Dp) {
    val colors = MaterialTheme.colorScheme
    val startRadius by animateDpAsState(if (folded) 24.dp else 10.dp,
        if (motion) tween(PathMotionMillis) else snap(), label = "folderCorner")
    Row(
        Modifier.width(width).semantics(mergeDescendants = true) { selected = true }
            .background(colors.primaryContainer, RoundedCornerShape(startRadius, 24.dp, 24.dp, startRadius))
            .heightIn(min = 34.dp).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedVisibility(showIcon,
            enter = if (motion) expandHorizontally(tween(PathMotionMillis)) + scaleIn() else EnterTransition.None,
            exit = if (motion) shrinkHorizontally(tween(PathMotionMillis)) + scaleOut() else ExitTransition.None) {
            val slot = Modifier.padding(end = 6.dp).size(18.dp)
            CompositionLocalProvider(LocalContentColor provides colors.onPrimaryContainer) {
                when {
                    atRoot -> Icon(Icons.Rounded.Storage, null, slot)
                    else -> group.PathIcon(slot, true)
                }
            }
        }
        Text(group.title, style = MaterialTheme.typography.titleSmall, color = colors.onPrimaryContainer,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun PathSeparator() {
    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(16.dp),
        tint = MaterialTheme.colorScheme.outline)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AnimatedContentScope.PathParents(
    parents: List<PasswordQuickFolderBreadcrumb>, onNavigate: (PasswordQuickFolderBreadcrumb) -> Unit, onMenuChange: (Boolean) -> Unit, motion: Boolean, first: Int = 0,
) {
    var expanded by remember(parents) { mutableStateOf(false) }
    if (expanded) DisposableEffect(Unit) {
        onMenuChange(true)
        onDispose { onMenuChange(false) }
    }
    val morph = remember { Morph(MaterialShapes.Square, MaterialShapes.Cookie6Sided) }
    val progress by transition.animateFloat(transitionSpec = { if (motion) tween(PathMotionMillis) else snap() },
        label = "foldParents") { if (it == EnterExitState.Visible) 1f else 0f }
    val colors = MaterialTheme.colorScheme
    Box {
        IconButton(onClick = hapticClick { expanded = true }) {
            Icon(Icons.Rounded.MoreHoriz, stringResource(R.string.password_picker_all_folders),
                Modifier.size(34.dp).drawBehind {
                    val outline = ApprovalMorphingPolygonShape(morph, progress).createOutline(size, layoutDirection, this)
                    rotate(60f * progress) { drawOutline(outline, colors.secondaryContainer) }
                }.padding(6.dp), tint = colors.onSecondaryContainer)
        }
        val density = LocalDensity.current
        val direction = LocalLayoutDirection.current
        val window = LocalWindowInfo.current.containerSize
        DropdownMenuPopup(expanded, onDismissRequest = { expanded = false }) {
            // The popup has its own Android window. Keep the path's interface and font scale.
            CompositionLocalProvider(LocalDensity provides density, LocalLayoutDirection provides direction) {
                val maxWidth = with(density) { (window.width.toDp() - 32.dp).coerceIn(120.dp, 296.dp) }
                val maxHeight = with(density) { (window.height.toDp() - 96.dp).coerceAtLeast(56.dp) }
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = colors.surfaceContainerLow,
                    shadowElevation = 6.dp,
                ) {
                    Column(
                        Modifier.widthIn(min = minOf(184.dp, maxWidth), max = maxWidth)
                            .width(IntrinsicSize.Max).heightIn(max = maxHeight)
                            .verticalScroll(rememberScrollState()).padding(4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        for (index in first until parents.size) {
                            val parent = parents[index]
                            PathParentItem(parent, index == 0, index == first, index == parents.lastIndex) {
                                expanded = false
                                onNavigate(parent)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PathParentItem(
    parent: PasswordQuickFolderBreadcrumb,
    isDatabase: Boolean,
    first: Boolean,
    last: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val top = if (first) 20.dp else 5.dp
    val bottom = if (last) 20.dp else 5.dp
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(top, top, bottom, bottom),
        color = if (isDatabase) colors.primaryContainer else colors.surfaceContainerHigh,
        contentColor = if (isDatabase) colors.onPrimaryContainer else colors.onSurface,
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp)
                .padding(start = 10.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                modifier = Modifier.size(32.dp),
                shape = if (isDatabase) RoundedCornerShape(50) else RoundedCornerShape(10.dp),
                color = if (isDatabase) colors.primary else colors.secondaryContainer,
                contentColor = if (isDatabase) colors.onPrimary else colors.onSecondaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isDatabase) Icon(Icons.Rounded.Storage, null, Modifier.size(19.dp))
                    else parent.PathIcon(Modifier.size(20.dp))
                }
            }
            Text(parent.title, style = MaterialTheme.typography.titleSmall,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun PasswordQuickFolderBreadcrumb.PathIcon(modifier: Modifier, open: Boolean = false) {
    val group = targetFilter as? CategoryFilter.KeePassGroupFilter
    if (group != null) GroupGlyph(group.databaseId, group.groupUuid, group.groupPath, modifier, open)
    else Icon(Icons.Rounded.FolderOpen, null, modifier)
}
