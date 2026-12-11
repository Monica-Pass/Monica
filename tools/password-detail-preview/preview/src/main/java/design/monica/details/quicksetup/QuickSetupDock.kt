package design.monica.details.quicksetup

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import design.monica.details.R
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import takagi.ru.monica.data.AppSettings
import takagi.ru.monica.data.BottomNavContentTab
import takagi.ru.monica.data.quickSetupTabOrder
import takagi.ru.monica.data.quickSetupVisibleTabs

@Composable
internal fun QuickSetupDockStep(
    settings: AppSettings,
    onDraggingChanged: (Boolean) -> Unit,
    onNavigationChanged: (order: List<BottomNavContentTab>, visibleTabs: List<BottomNavContentTab>) -> Unit,
) {
    val motionEnabled = LocalQuickSetupMotionEnabled.current
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val listState = rememberLazyListState()

    var order by remember(settings.bottomNavOrder) { mutableStateOf(settings.quickSetupTabOrder()) }
    val visibleSet = remember(settings.bottomNavVisibility, settings.bottomNavOrder) {
        settings.quickSetupVisibleTabs().toSet()
    }

    val reorderableState = rememberReorderableLazyListState(listState) { from, to ->
        val fromIdx = order.indexOfFirst { it.name == from.key }
        val toIdx = order.indexOfFirst { it.name == to.key }
        if (fromIdx >= 0 && toIdx >= 0 && fromIdx != toIdx) {
            order = order.toMutableList().apply { add(toIdx, removeAt(fromIdx)) }
            haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
        }
    }

    LaunchedEffect(reorderableState.isAnyItemDragging) {
        onDraggingChanged(reorderableState.isAnyItemDragging)
    }
    DisposableEffect(Unit) {
        onDispose { onDraggingChanged(false) }
    }

    fun commitOrder(nextOrder: List<BottomNavContentTab>) {
        if (nextOrder != settings.quickSetupTabOrder()) {
            onNavigationChanged(nextOrder, nextOrder.filter { it in visibleSet })
        }
    }

    val visibleOrderedPreview = remember(order, visibleSet) { order.filter { it in visibleSet } }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .testTag("quick_setup_BOTTOM_NAV"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
        userScrollEnabled = !reorderableState.isAnyItemDragging,
    ) {
        item(key = "dock_header") {
            Column(
                modifier = Modifier.padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                StepHeading(
                    title = stringResource(QuickSetupStep.BOTTOM_NAV.titleRes),
                    subtitle = stringResource(QuickSetupStep.BOTTOM_NAV.subtitleRes),
                )
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = colors.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.qs_preview_dock_label),
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            StatusPill(
                                text = stringResource(R.string.qs_preset_tabs_count, visibleOrderedPreview.size),
                                emphasized = true,
                            )
                        }
                        MonicaDockPreviewBar(tabs = visibleOrderedPreview)
                    }
                }
            }
        }

        itemsIndexed(order, key = { _, tab -> tab.name }) { index, tab ->
            ReorderableItem(
                state = reorderableState,
                key = tab.name,
                animateItemModifier = if (motionEnabled) {
                    Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null)
                } else {
                    Modifier
                },
            ) { dragging ->
                val shown = tab in visibleSet
                val isLastVisible = shown && visibleSet.size <= 1
                val visiblePosition = if (shown) visibleOrderedPreview.indexOf(tab) + 1 else -1
                val tabTitle = stringResource(tabLabelRes(tab))
                val moveUpLabel = stringResource(R.string.qs_dock_move_up, tabTitle)
                val moveDownLabel = stringResource(R.string.qs_dock_move_down, tabTitle)
                val dragCd = stringResource(R.string.qs_dock_drag_cd, tabTitle)

                val subtitle = when {
                    isLastVisible -> stringResource(R.string.qs_dock_min_guard)
                    tab == BottomNavContentTab.AUTHENTICATOR && shown ->
                        stringResource(R.string.qs_dock_visible_with_passkey, visiblePosition)
                    tab == BottomNavContentTab.AUTHENTICATOR ->
                        stringResource(R.string.qs_dock_hidden_with_passkey)
                    shown -> stringResource(R.string.qs_dock_visible_pos, visiblePosition)
                    else -> stringResource(R.string.qs_dock_hidden)
                }

                val rowBg by animateColorAsState(
                    targetValue = when {
                        dragging -> colors.secondaryContainer
                        shown -> colors.surfaceContainerLow
                        else -> colors.surfaceContainerLowest
                    },
                    animationSpec = if (motionEnabled) tween(140) else snap(),
                    label = "dockRowBg",
                )
                val elevation by animateDpAsState(
                    targetValue = if (dragging) 6.dp else 0.dp,
                    animationSpec = if (motionEnabled) tween(140) else snap(),
                    label = "dockRowElevation",
                )

                val rowShape = if (dragging) {
                    RoundedCornerShape(20.dp)
                } else {
                    groupedCardShape(index, order.size)
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = rowShape,
                    color = rowBg,
                    shadowElevation = elevation,
                    border = if (dragging) BorderStroke(1.5.dp, colors.primary) else null,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .toggleable(
                                    value = shown,
                                    enabled = !isLastVisible && !reorderableState.isAnyItemDragging,
                                    role = Role.Switch,
                                    onValueChange = { checked ->
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        val nextSet = if (checked) visibleSet + tab else visibleSet - tab
                                        if (nextSet.isNotEmpty()) {
                                            onNavigationChanged(order, order.filter { it in nextSet })
                                        }
                                    },
                                )
                                .testTag("quick_setup_toggle_${tab.name}")
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (shown) colors.primaryContainer else colors.surfaceContainerHigh),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = tabIcon(tab),
                                    contentDescription = null,
                                    tint = if (shown) colors.onPrimaryContainer else colors.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = tabTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (shown) colors.onSurface else colors.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isLastVisible) colors.primary else colors.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Switch(
                                checked = shown,
                                onCheckedChange = null,
                                enabled = !isLastVisible && !reorderableState.isAnyItemDragging,
                            )
                        }

                        // Direct drag handle (immediate drag without long-press delay) + accessibility actions
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .testTag("quick_setup_drag_${tab.name}")
                                .semantics {
                                    contentDescription = dragCd
                                    customActions = if (!reorderableState.isAnyItemDragging) {
                                        buildList {
                                            if (index > 0) {
                                                add(
                                                    CustomAccessibilityAction(moveUpLabel) {
                                                        val updated = order.toMutableList().apply {
                                                            add(index - 1, removeAt(index))
                                                        }
                                                        order = updated
                                                        commitOrder(updated)
                                                        true
                                                    },
                                                )
                                            }
                                            if (index < order.lastIndex) {
                                                add(
                                                    CustomAccessibilityAction(moveDownLabel) {
                                                        val updated = order.toMutableList().apply {
                                                            add(index + 1, removeAt(index))
                                                        }
                                                        order = updated
                                                        commitOrder(updated)
                                                        true
                                                    },
                                                )
                                            }
                                        }
                                    } else {
                                        emptyList()
                                    }
                                }
                                .draggableHandle(
                                    onDragStarted = {
                                        haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                                    },
                                    onDragStopped = {
                                        commitOrder(order)
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DragHandle,
                                contentDescription = null,
                                tint = if (dragging) colors.primary else colors.onSurfaceVariant,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }
        }

        // Fixed Settings row
        item(key = "dock_settings") {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .testTag("quick_setup_dock_settings"),
                shape = RoundedCornerShape(20.dp),
                color = colors.surfaceContainer,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceContainerHighest),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.qs_tab_settings),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.qs_dock_settings_kept),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    Switch(
                        checked = true,
                        onCheckedChange = null,
                        enabled = false,
                    )
                }
            }
        }

        item(key = "dock_footnote") {
            Text(
                text = stringResource(R.string.qs_dock_passkey_note),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
            )
        }
    }
}
