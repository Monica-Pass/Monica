package design.monica.details.dockfab
import androidx.compose.material.icons.rounded.Search

import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalView
import takagi.ru.monica.ui.haptic.AndroidInteractionHapticDevice
import takagi.ru.monica.ui.haptic.dispatchInteractionHaptic
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import design.monica.details.R
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import takagi.ru.monica.ui.components.MonicaExpandableContent

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DockEditor(
    dock: List<Entry>,
    selected: Entry,
    slots: List<Entry?>,
    unused: List<Entry>,
    autoHide: Boolean,
    onSelect: (Entry) -> Unit,
    onSlot: (Int) -> Unit,
    onSwap: () -> Unit,
    onReorder: (Int, Int) -> Unit,
    onAdd: (Entry) -> Unit,
    onHide: (Entry) -> Unit,
    onAutoHide: (Boolean) -> Unit,
    onReset: () -> Unit,
    onBack: () -> Unit,
    onPreviewSearch: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val view = LocalView.current
    val haptics = remember(view) { AndroidInteractionHapticDevice(view.context, view) }
    val listState = rememberLazyListState()
    // Tapping the open row or sorting closes the editor without changing the preview.
    var collapsedPage by remember { mutableStateOf<Entry?>(null) }
    val currentPage by rememberUpdatedState(selected)
    val expanded = collapsedPage != selected
    LaunchedEffect(selected) { if (collapsedPage != selected) collapsedPage = null }
    fun selectPage(page: Entry) {
        collapsedPage = null
        onSelect(page)
    }
    val currentDock by rememberUpdatedState(dock)
    val currentOnReorder by rememberUpdatedState(onReorder)
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        val fromIdx = currentDock.indexOfFirst { it.name == from.key }
        val toIdx = currentDock.indexOfFirst { it.name == to.key }
        if (fromIdx >= 0 && toIdx >= 0 && fromIdx != toIdx) currentOnReorder(fromIdx, toIdx)
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = cs.surfaceContainerLowest,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.df_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.df_back))
                    }
                },
                actions = {
                    IconButton(onClick = onPreviewSearch, modifier = Modifier.testTag("preview_search")) {
                        Icon(Icons.Rounded.Search, stringResource(R.string.df_preview_search))
                    }
                    FilledTonalIconButton(onClick = onReset, modifier = Modifier.padding(end = 8.dp).testTag("reset")) {
                        Icon(Icons.Rounded.RestartAlt, stringResource(R.string.df_reset))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = cs.surfaceContainerLowest,
                    scrolledContainerColor = cs.surfaceContainerLow,
                ),
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            item(key = "stage") {
                Surface(shape = RoundedCornerShape(28.dp), color = cs.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                    DockStage(dock, selected, slots, autoHide, ::selectPage, onSlot, Modifier.fillMaxWidth().padding(12.dp))
                }
            }
            item(key = "dock_hdr") { SectionLabel(R.string.df_dock) }
            itemsIndexed(dock, key = { _, entry -> entry.name }) { index, entry ->
                ReorderableItem(reorderState, key = entry.name) { isDragging ->
                    DockRow(
                        entry = entry,
                        isSelected = expanded && entry == selected,
                        isDragging = isDragging,
                        isFirst = index == 0,
                        isLast = index == dock.lastIndex,
                        canHide = dock.size > 1,
                        slots = slots,
                        dragModifier = Modifier.longPressDraggableHandle(
                            enabled = dock.size > 1,
                            onDragStarted = {
                                collapsedPage = currentPage
                                dispatchInteractionHaptic(true, 1, haptics)
                            },
                        ),
                        onSelect = {
                            if (expanded && entry == selected) collapsedPage = entry
                            else selectPage(entry)
                        },
                        onSlot = { if (expanded && entry == selected) onSlot(it) },
                        onSwap = { if (expanded && entry == selected) onSwap() },
                        onHide = { onHide(entry) },
                    )
                }
            }
            if (unused.isNotEmpty()) {
                item(key = "unused_hdr") { SectionLabel(R.string.df_unused) }
                itemsIndexed(unused, key = { _, entry -> "u_${entry.name}" }) { index, entry ->
                    UnusedRow(entry, index == 0, index == unused.lastIndex) { onAdd(entry) }
                }
            }
            item(key = "auto_hide_item") { AutoHideCard(autoHide, onAutoHide) }
        }
    }
}

@Composable
private fun SectionLabel(textRes: Int) {
    Text(
        text = stringResource(textRes),
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 14.dp, bottom = 4.dp),
    )
}

@Composable
private fun DockRow(
    entry: Entry,
    isSelected: Boolean,
    isDragging: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    canHide: Boolean,
    slots: List<Entry?>,
    dragModifier: Modifier,
    onSelect: () -> Unit,
    onSlot: (Int) -> Unit,
    onSwap: () -> Unit,
    onHide: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    var displayedSlots by remember { mutableStateOf(slots) }
    if (isSelected) SideEffect { displayedSlots = slots }
    val motion = spring<androidx.compose.ui.unit.Dp>(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)
    val popped = isSelected || isDragging
    val topR by animateDpAsState(if (popped) 22.dp else if (isFirst) 24.dp else 6.dp, motion, label = "topR")
    val botR by animateDpAsState(if (popped) 22.dp else if (isLast) 24.dp else 6.dp, motion, label = "botR")
    val badgeR by animateDpAsState(if (isSelected) 18.dp else 11.dp, motion, label = "badgeR")
    val elev by animateDpAsState(if (isDragging) 6.dp else 0.dp, label = "elev")
    val bg by animateColorAsState(if (isDragging) cs.surfaceContainerHighest else if (isSelected) cs.secondaryContainer else cs.surfaceContainer, label = "bg")
    val badgeBg by animateColorAsState(if (isSelected) cs.primary else cs.surfaceContainerHighest, label = "badgeBg")
    val badgeFg by animateColorAsState(if (isSelected) cs.onPrimary else cs.onSurfaceVariant, label = "badgeFg")

    Surface(shape = RoundedCornerShape(topR, topR, botR, botR), color = bg, shadowElevation = elev, modifier = Modifier.fillMaxWidth()) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().testTag("row_${entry.name}").padding(end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(dragModifier.weight(1f).heightIn(min = 50.dp).clickable(onClick = onSelect)
                    .padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(36.dp).clip(RoundedCornerShape(badgeR)).background(badgeBg), Alignment.Center) {
                        Icon(entry.icon, null, tint = badgeFg, modifier = Modifier.size(19.dp))
                    }
                    Text(
                        text = stringResource(entry.label),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isSelected) cs.onSecondaryContainer else cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onHide, enabled = canHide, modifier = Modifier.size(36.dp).testTag("hide_${entry.name}")) {
                    Icon(Icons.Rounded.Remove, stringResource(R.string.df_remove), tint = if (canHide) cs.onSurfaceVariant else cs.onSurface.copy(alpha = 0.28f), modifier = Modifier.size(18.dp))
                }
            }
            MonicaExpandableContent(isSelected) {
                Surface(shape = RoundedCornerShape(16.dp), color = cs.surfaceContainerLowest, modifier = Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, bottom = 6.dp)) {
                    Column(Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                            Text(stringResource(R.string.df_fab), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = cs.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp))
                            Surface(onClick = onSwap, shape = CircleShape, color = cs.surfaceContainerHigh, contentColor = cs.onSurface, modifier = Modifier.testTag("swap")) {
                                Row(Modifier.padding(horizontal = 10.dp, vertical = 5.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.SwapHoriz, null, Modifier.size(15.dp))
                                    Text(stringResource(R.string.df_swap), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(6.dp)) {
                            SlotTile(0, R.string.df_left, displayedSlots.getOrNull(0), { onSlot(0) }, Modifier.weight(1f))
                            SlotTile(1, R.string.df_above, displayedSlots.getOrNull(1), { onSlot(1) }, Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SlotTile(index: Int, roleRes: Int, entry: Entry?, onClick: () -> Unit, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val filled = entry != null
    Surface(onClick = onClick, shape = RoundedCornerShape(14.dp), color = if (filled) cs.primaryContainer else cs.surfaceContainer, contentColor = if (filled) cs.onPrimaryContainer else cs.onSurfaceVariant, modifier = modifier.fillMaxHeight().testTag("slot_$index")) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            Box(Modifier.size(30.dp).clip(CircleShape).background(if (filled) cs.primary else cs.surfaceContainerHigh), Alignment.Center) {
                Icon(entry?.icon ?: Icons.Rounded.Add, null, tint = if (filled) cs.onPrimary else cs.onSurfaceVariant, modifier = Modifier.size(16.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(roleRes), style = MaterialTheme.typography.labelSmall, color = if (filled) cs.onPrimaryContainer.copy(alpha = 0.72f) else cs.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(stringResource(entry?.label ?: R.string.df_empty), style = MaterialTheme.typography.labelLarge, fontSize = 13.sp, fontWeight = if (filled) FontWeight.SemiBold else FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun UnusedRow(entry: Entry, isFirst: Boolean, isLast: Boolean, onAdd: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val top = if (isFirst) 24.dp else 6.dp
    val bot = if (isLast) 24.dp else 6.dp
    Surface(onClick = onAdd, shape = RoundedCornerShape(top, top, bot, bot), color = cs.surfaceContainerLow, modifier = Modifier.fillMaxWidth().testTag("add_${entry.name}")) {
        Row(Modifier.padding(start = 14.dp, end = 10.dp, top = 9.dp, bottom = 9.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(cs.surfaceContainerHigh), Alignment.Center) {
                Icon(entry.icon, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
            Text(stringResource(entry.label), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = cs.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Surface(shape = CircleShape, color = cs.primaryContainer, contentColor = cs.onPrimaryContainer) {
                Row(Modifier.padding(horizontal = 10.dp, vertical = 5.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Add, null, Modifier.size(15.dp))
                    Text(stringResource(R.string.df_add), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun AutoHideCard(autoHide: Boolean, onAutoHide: (Boolean) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(24.dp)
    Box(Modifier.padding(top = 14.dp)) {
        Surface(shape = shape, color = cs.surfaceContainer, modifier = Modifier.fillMaxWidth().clip(shape).toggleable(autoHide, role = Role.Switch, onValueChange = onAutoHide).testTag("auto_hide")) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Box(Modifier.size(36.dp).clip(CircleShape).background(if (autoHide) cs.tertiaryContainer else cs.surfaceContainerHigh), Alignment.Center) {
                    Icon(Icons.Rounded.VisibilityOff, null, tint = if (autoHide) cs.onTertiaryContainer else cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
                Text(stringResource(R.string.df_auto_hide), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = cs.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Switch(checked = autoHide, onCheckedChange = null)
            }
        }
    }
}
