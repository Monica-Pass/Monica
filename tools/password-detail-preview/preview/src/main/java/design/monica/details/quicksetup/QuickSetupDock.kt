package design.monica.details.quicksetup

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import design.monica.details.R
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@Composable
internal fun QuickSetupDock(
    state: QuickSetupPreviewState,
    motionEnabled: Boolean,
    onToggle: (QuickSetupTab) -> Unit,
    onMove: (QuickSetupTab, QuickSetupTab) -> Unit,
) {
    val listState = rememberLazyListState()
    val haptics = LocalHapticFeedback.current
    val reorderable = rememberReorderableLazyListState(listState) { from, to ->
        // Only tab rows are reorder targets; the preview and fixed Settings stay in place.
        val tab = QuickSetupTab.entries.firstOrNull { it.name == from.key }
        val target = QuickSetupTab.entries.firstOrNull { it.name == to.key }
        if (tab != null && target != null && tab != target) {
            onMove(tab, target)
            haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("qs_step_BOTTOM_NAV"),
        state = listState,
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        userScrollEnabled = !reorderable.isAnyItemDragging,
    ) {
        item(key = "dock_header") {
            Column(Modifier.padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                StepTitleBlock(
                    stringResource(QuickSetupStep.BOTTOM_NAV.titleRes),
                    stringResource(QuickSetupStep.BOTTOM_NAV.subtitleRes),
                )
                LiveBottomNavStage(
                    visibleTabs = state.visibleTabsInOrder,
                    headerLabel = stringResource(R.string.qs_design_dock_preview_title),
                    hintText = stringResource(R.string.qs_design_dock_preview_hint),
                )
            }
        }
        itemsIndexed(state.tabOrder, key = { _, tab -> tab.name }) { index, tab ->
            ReorderableItem(
                state = reorderable,
                key = tab.name,
                animateItemModifier = if (motionEnabled) {
                    Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null)
                } else Modifier,
            ) { dragging ->
                val name = stringResource(tab.labelRes)
                val shown = tab in state.visibleTabs
                val only = shown && state.visibleTabs.size == 1
                val up = stringResource(R.string.qs_design_dock_move_up, name)
                val down = stringResource(R.string.qs_design_dock_move_down, name)
                val reorderLabel = stringResource(R.string.qs_design_dock_drag_label, name)
                val color by animateColorAsState(
                    if (dragging) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                    animationSpec = if (motionEnabled) tween(140) else snap(),
                    label = "dockRowColor",
                )
                val lift by animateDpAsState(
                    if (dragging) 6.dp else 0.dp,
                    animationSpec = if (motionEnabled) tween(140) else snap(),
                    label = "dockRowLift",
                )
                fun moveTo(target: QuickSetupTab): Boolean {
                    if (reorderable.isAnyItemDragging) return false
                    onMove(tab, target)
                    return true
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = color,
                    shadowElevation = lift,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ExpressiveSwitchRow(
                            icon = tab.icon,
                            title = name,
                            checked = shown,
                            onCheckedChange = { if (!reorderable.isAnyItemDragging) onToggle(tab) },
                            modifier = Modifier.weight(1f).testTag("qs_dock_toggle_${tab.name}"),
                            subtitle = if (only) stringResource(R.string.qs_design_dock_min_guard) else null,
                            enabled = !only,
                            containerColor = Color.Transparent,
                        )
                        Box(
                            modifier = Modifier.size(48.dp)
                                .testTag("qs_dock_drag_${tab.name}")
                                .semantics {
                                    contentDescription = reorderLabel
                                    customActions = buildList {
                                        state.tabOrder.getOrNull(index - 1)?.let { target ->
                                            add(CustomAccessibilityAction(up) { moveTo(target) })
                                        }
                                        state.tabOrder.getOrNull(index + 1)?.let { target ->
                                            add(CustomAccessibilityAction(down) { moveTo(target) })
                                        }
                                    }
                                }
                                .draggableHandle(onDragStarted = {
                                    haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                                }),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DragIndicator,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = if (dragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        item(key = "dock_settings_note") {
            Text(
                stringResource(R.string.qs_design_dock_settings_locked),
                modifier = Modifier.padding(top = 10.dp, start = 4.dp, end = 4.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
