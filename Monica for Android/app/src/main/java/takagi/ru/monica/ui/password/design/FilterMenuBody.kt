@file:OptIn(ExperimentalLayoutApi::class)

package takagi.ru.monica.ui.password.design

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.TextAutoSize
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState
import takagi.ru.monica.R
import takagi.ru.monica.ui.components.MonicaTileGrid
import takagi.ru.monica.ui.components.rememberDirectReorderScroller
import takagi.ru.monica.ui.reorderList
import takagi.ru.monica.ui.accountsync.LocalApprovalMotionEnabled
import takagi.ru.monica.ui.components.MonicaExpandableContent
import takagi.ru.monica.ui.components.MonicaExpansionChevron
import takagi.ru.monica.ui.animation.AnimationUtils
import takagi.ru.monica.ui.components.localExpressiveMotionEnabled
import takagi.ru.monica.ui.haptic.rememberHapticFeedback
import kotlinx.coroutines.launch

import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import takagi.ru.monica.ui.password.SoftTone
import takagi.ru.monica.viewmodel.CategoryFilter

internal data class FilterOption(val name: String, val icon: ImageVector, val tone: SoftTone? = null,
    val target: CategoryFilter? = null, val editable: Boolean = false, val status: Color? = null,
    val key: String = name)

internal enum class FilterGroup(val title: Int, val icon: ImageVector) {
    Database(R.string.password_picker_filter_database, Icons.Rounded.Storage),
    Folders(R.string.keepass_native_groups, Icons.Rounded.Folder),
    Quick(R.string.category_selection_menu_quick_filters, Icons.Rounded.Tune),
    Tags(R.string.note_tags, Icons.AutoMirrored.Rounded.Label),
}

internal data class FilterSection(
    val group: FilterGroup,
    val options: List<FilterOption>,
    val selected: List<Int>,
)

private const val DatabaseRows = 5
private val FilterTileShape = RoundedCornerShape(6.dp)

@Composable
internal fun FilterMenuBody(
    sections: List<FilterSection>,
    onChoose: (FilterGroup, Int) -> Unit,
    open: FilterGroup?,
    onOpen: (FilterGroup?) -> Unit,
    onCreate: (() -> Unit)?,
    editing: Boolean,
    onEdit: () -> Unit,
    onRename: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val haptic = rememberHapticFeedback()
    val columns = if (LocalDensity.current.fontScale > 1.25f) 1 else 2
    val pageSize = columns * DatabaseRows
    val databases = sections.first { it.group == FilterGroup.Database }
    val selectedPage = (databases.selected.firstOrNull() ?: 0) / pageSize
    val pager = rememberPagerState(initialPage = selectedPage) { (databases.options.size + pageSize - 1) / pageSize }
    LaunchedEffect(open, editing, pageSize, selectedPage) {
        if (open == FilterGroup.Database && !editing) pager.scrollToPage(selectedPage)
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        val body = Modifier.weight(1f, fill = false).testTag("filter_scroll_body")
        if (editing) {
            EditFilters(sections, body,
                onRename = { haptic.performLightClick(); onRename(it) },
                onMove = { from, to -> haptic.performLightClick(); onMove(from, to) })
        } else {
            val scroll = rememberScrollState()
            val expandedSection = remember { BringIntoViewRequester() }
            // Reveal the restored section once, without moving the list on subsequent taps.
            LaunchedEffect(Unit) {
                if (open != null) {
                    withFrameNanos { }
                    expandedSection.bringIntoView()
                }
            }
            Column(body.verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                sections.forEachIndexed { index, section ->
                    val expanded = open == section.group
                    Surface(
                        modifier = if (expanded) Modifier.bringIntoViewRequester(expandedSection) else Modifier,
                        shape = groupShape(index == 0, index == sections.lastIndex),
                        color = colors.surfaceContainerLow) {
                        Column {
                            SectionTitle(section, expanded, pager) {
                                haptic.performLightClick()
                                onOpen(if (expanded) null else section.group)
                            }
                            MonicaExpandableContent(expanded || section.group == FilterGroup.Database) {
                                Column(Modifier.padding(start = 6.dp, end = 6.dp, bottom = 6.dp)) {
                                    val choose = { item: Int -> haptic.performLightClick(); onChoose(section.group, item) }
                                    when (section.group) {
                                        FilterGroup.Quick -> ShortcutGrid(section, choose)
                                        FilterGroup.Tags -> TagOptions(section, choose)
                                        FilterGroup.Database -> DatabaseOptions(section, expanded, pager, columns, choose)
                                        FilterGroup.Folders -> FolderOptions(section, choose)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 40.dp) {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp).height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton({ haptic.performLightClick(); onCreate?.invoke() }, Modifier.weight(1.3f).fillMaxHeight(), enabled = onCreate != null,
                    contentPadding = PaddingValues(start = 11.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)) {
                    Icon(Icons.Rounded.CreateNewFolder, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.new_category), Modifier.weight(1f),
                        style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Start)
                }
                Button({ haptic.performLightClick(); onEdit() }, Modifier.weight(1f).fillMaxHeight(),
                    contentPadding = PaddingValues(start = 11.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    colors = if (editing) ButtonDefaults.buttonColors() else ButtonDefaults.buttonColors(
                        containerColor = colors.surfaceContainerHighest, contentColor = colors.onSurface)) {
                    Icon(if (editing) Icons.Rounded.Check else Icons.Rounded.Edit, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(if (editing) R.string.filter_panel_done else R.string.edit), Modifier.weight(1f),
                        style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Start)
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(section: FilterSection, expanded: Boolean, pager: PagerState, toggle: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val summary = when {
        section.selected.size > 1 -> stringResource(R.string.autofill_save_scope_count, section.selected.size)
        section.selected.isEmpty() -> null
        section.selected.single() == 0 && section.group != FilterGroup.Quick -> stringResource(R.string.generator_history_all)
        else -> section.options[section.selected.first()].name
    }
    Row(Modifier.fillMaxWidth()
        .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = toggle)
        .heightIn(min = 40.dp).padding(start = 11.dp, end = 10.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        val showPages = expanded && section.group == FilterGroup.Database && pager.pageCount > 1
        if (!showPages || LocalDensity.current.fontScale <= 1.4f) {
            Icon(section.group.icon, null, Modifier.size(18.dp), tint = if (expanded) colors.primary else colors.onSurfaceVariant)
        }
        val detail = summary.takeUnless { expanded || section.group == FilterGroup.Database }
        val stacked = LocalDensity.current.fontScale > 1.4f
        Column(Modifier.weight(1f)) {
            val fitPager = stacked && showPages
            Text(stringResource(section.group.title), style = MaterialTheme.typography.titleSmall,
                autoSize = if (fitPager) TextAutoSize.StepBased(11.sp, 14.sp) else null,
                maxLines = if (fitPager) 1 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.Bold, color = if (expanded) colors.primary else colors.onSurface)
            if (stacked && detail != null) Text(detail, style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (!stacked && detail != null) Text(detail, Modifier.widthIn(max = 92.dp),
            style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (showPages) Row(verticalAlignment = Alignment.CenterVertically) { PageControls(pager) }
        MonicaExpansionChevron(expanded, null, Modifier.size(20.dp), colors.onSurfaceVariant)
    }
}

@Composable
private fun PageControls(pager: PagerState) {
    val scope = rememberCoroutineScope()
    val haptic = rememberHapticFeedback()
    val animate = localExpressiveMotionEnabled() && LocalApprovalMotionEnabled.current
    fun move(delta: Int) {
        haptic.performLightClick()
        val target = (pager.currentPage + delta).coerceIn(0, pager.pageCount - 1)
        scope.launch {
            if (animate) pager.animateScrollToPage(target) else pager.scrollToPage(target)
        }
    }
    IconButton({ move(-1) }, Modifier.size(36.dp), enabled = pager.currentPage > 0) {
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.qs_previous), Modifier.size(18.dp))
    }
    Text(stringResource(R.string.transfer_items_progress, pager.currentPage + 1, pager.pageCount),
        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1)
    IconButton({ move(1) }, Modifier.size(36.dp), enabled = pager.currentPage < pager.pageCount - 1) {
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.qs_next), Modifier.size(18.dp))
    }
}

@Composable
private fun ShortcutGrid(section: FilterSection, choose: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.labelMedium
    val measure = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Use the widest label in each column so both rows share the same leading edges.
        val widths = remember(section.options, measure, style, density) {
            section.options.map { item ->
                val label = measure.measure(item.name, style, maxLines = 1).size.width
                with(density) { label.toDp() } + 31.dp // insets, icon, gap and rounding
            }
        }
        val threeColumns = List(3) { column ->
            (column until widths.size step 3).maxOfOrNull { widths[it] } ?: 0.dp
        }
        val columns = when {
            threeColumns.fold(8.dp) { total, width -> total + width } <= maxWidth -> 3
            (widths.maxOrNull() ?: 0.dp) * 2 + 4.dp <= maxWidth -> 2
            else -> 1
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            section.options.indices.chunked(columns).forEach { line ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    line.forEach { index ->
                        val item = section.options[index]
                        val selected = index in section.selected
                        val ink = if (selected) colors.onPrimaryContainer else colors.onSurface
                        val weight = if (columns == 3) threeColumns[index % 3].value else 1f
                        Row(Modifier.weight(weight).fillMaxHeight().clip(FilterTileShape)
                            .background(if (selected) colors.primaryContainer else colors.surfaceContainerHigh)
                            .toggleable(selected, role = Role.Checkbox) { choose(index) }
                            .heightIn(min = 40.dp).padding(start = 6.dp, end = 3.dp, top = 5.dp, bottom = 5.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(if (selected) Icons.Rounded.Check else item.icon, null, Modifier.size(16.dp),
                                tint = if (selected) ink else colors.primary)
                            Text(item.name, style = style, color = ink, textAlign = TextAlign.Start)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DatabaseOptions(
    section: FilterSection,
    expanded: Boolean,
    pager: PagerState,
    columns: Int,
    choose: (Int) -> Unit,
) {
    if (!localExpressiveMotionEnabled()) {
        if (expanded) DatabaseGrid(section, pager, columns, choose) else DatabaseRow(section, choose)
        return
    }
    // Keep the grid behind the shrinking viewport until the single row takes over.
    AnimatedContent(
        targetState = expanded,
        modifier = Modifier.fillMaxWidth().testTag("compact_database_viewport"),
        contentAlignment = Alignment.TopStart,
        transitionSpec = {
            val handoff = if (targetState) 0 else AnimationUtils.DURATION_SHORT
            fadeIn(tween(AnimationUtils.DURATION_SHORT, delayMillis = handoff))
                .togetherWith(fadeOut(tween(AnimationUtils.DURATION_SHORT, delayMillis = handoff)))
                .using(SizeTransform(clip = true) { _, _ -> AnimationUtils.expansionSizeSpec })
        },
        label = "databaseFilterLayout",
    ) { grid ->
        val active = grid == expanded
        val select: (Int) -> Unit = if (active) choose else { _ -> }
        Box(if (active) Modifier else Modifier.clearAndSetSemantics { }) {
            if (grid) DatabaseGrid(section, pager, columns, select) else DatabaseRow(section, select)
        }
    }
}

@Composable
private fun DatabaseRow(section: FilterSection, choose: (Int) -> Unit) {
    val selected = section.selected.firstOrNull() ?: 0
    val state = rememberLazyListState(initialFirstVisibleItemIndex = if (selected == 1) 0 else selected)
    LaunchedEffect(selected) {
        val layout = state.layoutInfo
        val item = layout.visibleItemsInfo.firstOrNull { it.index == selected }
        if (item == null || item.offset < 0 || item.offset + item.size > layout.viewportEndOffset) {
            state.scrollToItem(selected)
        }
    }
    LazyRow(Modifier.fillMaxWidth().testTag("compact_database_row"), state = state,
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        items(section.options.size) { index ->
            DatabaseChoice(section.options[index], index == selected,
                Modifier.widthIn(max = 180.dp).heightIn(min = 40.dp), maxLines = 1) { choose(index) }
        }
    }
}

@Composable
private fun DatabaseChoice(option: FilterOption, selected: Boolean, modifier: Modifier, maxLines: Int, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val ink = if (selected) colors.onPrimaryContainer else colors.onSurface
    Row(modifier.clip(FilterTileShape)
        .background(if (selected) colors.primaryContainer else colors.surfaceContainerHigh)
        .selectable(selected, role = Role.RadioButton, onClick = onClick)
        .padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box {
            Icon(if (selected) Icons.Rounded.Check else option.icon, null, Modifier.size(16.dp),
                tint = if (selected) ink else colors.onSurfaceVariant)
            option.status?.let { Box(Modifier.align(Alignment.BottomEnd).size(5.dp).background(it, CircleShape)) }
        }
        Text(option.name, style = MaterialTheme.typography.labelMedium, color = ink,
            maxLines = maxLines, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun DatabaseGrid(section: FilterSection, pager: PagerState, columns: Int, choose: (Int) -> Unit) {
    val style = MaterialTheme.typography.labelMedium
    val rowHeight = with(LocalDensity.current) { maxOf(40.dp, style.lineHeight.toDp() * 2 + 6.dp) }
    val rows = section.options.indices.chunked(columns)
    HorizontalPager(state = pager, pageSpacing = 8.dp, verticalAlignment = Alignment.Top) { page ->
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            // Keep the popup stationary even when the last page is only partially full.
            repeat(minOf(rows.size, DatabaseRows)) { row ->
                val indices = rows.getOrNull(page * DatabaseRows + row).orEmpty()
                Row(Modifier.fillMaxWidth().height(rowHeight), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    indices.forEach { index ->
                        DatabaseChoice(section.options[index], index in section.selected,
                            Modifier.weight(1f).fillMaxHeight(), maxLines = 2) { choose(index) }
                    }
                    if (indices.size < columns) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun FolderOptions(section: FilterSection, choose: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.labelMedium
    val measure = rememberTextMeasurer()
    val gap = 4.dp
    val iconSize = 16.dp
    val iconGap = 5.dp
    val padding = PaddingValues(start = 6.dp, end = 3.dp, top = 5.dp, bottom = 5.dp)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val direction = androidx.compose.ui.platform.LocalLayoutDirection.current
        val labelWidth = with(LocalDensity.current) {
            val halfWidth = (constraints.maxWidth - gap.roundToPx()) / 2
            val insets = padding.calculateLeftPadding(direction).roundToPx() + padding.calculateRightPadding(direction).roundToPx()
            halfWidth - insets - iconSize.roundToPx() - iconGap.roundToPx()
        }
        val rows = remember(section.options, measure, style, labelWidth) {
            val fits = section.options.mapIndexed { index, option ->
                index > 0 && measure.measure(option.name, style, maxLines = 1).size.width <= labelWidth
            }
            // Keep “All folders” and unpaired names full width without reordering folders.
            buildList {
                var index = 0
                while (index < fits.size) {
                    val count = if (fits[index] && fits.getOrNull(index + 1) == true) 2 else 1
                    add(index until index + count)
                    index += count
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            rows.forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { index ->
                        val option = section.options[index]
                        val checked = index in section.selected
                        val ink = if (checked) colors.onPrimaryContainer else colors.onSurface
                        Row(Modifier.weight(1f).clip(FilterTileShape)
                            .background(if (checked) colors.primaryContainer else colors.surfaceContainerHigh)
                            .selectable(checked, role = Role.RadioButton) { choose(index) }
                            .heightIn(min = 40.dp).padding(padding),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(iconGap)) {
                            if (checked) Icon(Icons.Rounded.Check, null, Modifier.size(iconSize), tint = ink)
                            else option.FolderIcon(Modifier.size(iconSize), colors.primary)
                            Text(option.name, style = style, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TagOptions(section: FilterSection, choose: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        section.options.forEachIndexed { index, option ->
            val checked = index in section.selected
            val ink = if (checked) colors.onPrimaryContainer else option.tone?.content ?: colors.onSurface
            Row(Modifier.clip(RoundedCornerShape(12.dp))
                .background(if (checked) colors.primaryContainer else option.tone?.container ?: colors.surfaceContainerHigh)
                .toggleable(checked, role = Role.Checkbox) { choose(index) }
                .heightIn(min = 40.dp).padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) {
                    if (checked) Icon(Icons.Rounded.Check, null, Modifier.size(14.dp), ink)
                    else if (option.tone == null) Icon(option.icon, null, Modifier.size(14.dp), ink)
                    else Box(Modifier.size(7.dp).background(ink, CircleShape))
                }
                Text(option.name, style = MaterialTheme.typography.labelLarge, color = ink,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun EditFilters(
    sections: List<FilterSection>,
    modifier: Modifier,
    onRename: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val haptic = rememberHapticFeedback()
    val animatePlacement = localExpressiveMotionEnabled()
    val up = stringResource(R.string.move_up)
    val down = stringResource(R.string.move_down)
    val folders = sections.first { it.group == FilterGroup.Folders }.options.filter { it.editable }
    val filters = sections.first { it.group == FilterGroup.Quick }.options
    // Only tiles participate in sorting. Full-width rows share the same scroll area.
    var draft by remember(filters) { mutableStateOf(filters) }
    // The gesture detector can outlive a reorder. Resolve both positions against the latest lists.
    val finishDrag by rememberUpdatedState<(String) -> Unit> { key ->
        val from = filters.indexOfFirst { it.key == key }
        val to = draft.indexOfFirst { it.key == key }
        if (from >= 0 && to >= 0 && from != to) onMove(from, to)
    }
    val grid = rememberLazyGridState()
    val reorder = rememberReorderableLazyGridState(
        grid,
        // Keep the center of the first visible row outside the auto-scroll zone for horizontal drags.
        scrollThreshold = 16.dp,
        scroller = rememberDirectReorderScroller(grid),
    ) { from, to ->
        val source = draft.indexOfFirst { it.key == from.key }
        val target = draft.indexOfFirst { it.key == to.key }
        if (source >= 0 && target >= 0 && source != target) {
            draft = reorderList(draft, source, target)
            haptic.performSliderTick()
        }
    }
    MonicaTileGrid(
        state = grid,
        modifier = modifier,
        contentPadding = PaddingValues(0.dp),
        verticalSpacing = 2.dp,
        horizontalSpacing = 4.dp,
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text(stringResource(FilterGroup.Folders.title), Modifier.padding(start = 10.dp, top = 10.dp, bottom = 6.dp),
                style = MaterialTheme.typography.titleSmall, color = colors.primary)
        }
        itemsIndexed(folders, span = { _, _ -> GridItemSpan(maxLineSpan) }) { index, folder ->
            Surface(shape = groupShape(index == 0, index == folders.lastIndex), color = colors.surfaceContainerLow) {
                EditFilterRow(folder) {
                    IconButton({ onRename(index) }) {
                        Icon(Icons.Rounded.Edit, stringResource(R.string.rename_category), Modifier.size(18.dp))
                    }
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text(stringResource(FilterGroup.Quick.title), Modifier.padding(start = 10.dp, top = 12.dp, bottom = 3.dp),
                style = MaterialTheme.typography.titleSmall, color = colors.primary)
        }
        itemsIndexed(draft, key = { _, filter -> filter.key }) { index, filter ->
            ReorderableItem(
                reorder, filter.key,
                modifier = Modifier.padding(vertical = 1.dp),
                animateItemModifier = if (animatePlacement) {
                    Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null)
                } else Modifier,
            ) { dragging ->
                Surface(
                    modifier = Modifier.testTag("edit_quick_filter_" + filter.key)
                        .longPressDraggableHandle(
                            enabled = filters.size > 1,
                            onDragStarted = { haptic.performLongPress() },
                            onDragStopped = { finishDrag(filter.key) },
                        )
                        .semantics(mergeDescendants = true) {
                            customActions = buildList {
                                if (index > 0) add(CustomAccessibilityAction(up) { onMove(index, index - 1); true })
                                if (index < filters.lastIndex) add(CustomAccessibilityAction(down) { onMove(index, index + 1); true })
                            }
                        },
                    shape = FilterTileShape,
                    color = if (dragging) colors.secondaryContainer else colors.surfaceContainerLow,
                    shadowElevation = if (dragging) 3.dp else 0.dp,
                ) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(filter.icon, null, Modifier.size(18.dp), tint = colors.primary)
                        Text(filter.name, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge,
                            autoSize = TextAutoSize.StepBased(11.sp, 14.sp),
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun EditFilterRow(item: FilterOption, trailing: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(start = 11.dp),
        verticalAlignment = Alignment.CenterVertically) {
        item.FolderIcon(Modifier.size(18.dp), MaterialTheme.colorScheme.onSurfaceVariant)
        Text(item.name, Modifier.weight(1f).padding(horizontal = 4.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodyMedium)
        trailing()
    }
}

@Composable
private fun FilterOption.FolderIcon(modifier: Modifier, tint: Color) {
    val group = target as? CategoryFilter.KeePassGroupFilter
    if (group == null) Icon(icon, null, modifier, tint)
    else CompositionLocalProvider(LocalContentColor provides tint) {
        GroupGlyph(group.databaseId, group.groupUuid, group.groupPath, modifier)
    }
}
