package takagi.ru.monica.ui.quicksetup

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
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
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import takagi.ru.monica.R
import takagi.ru.monica.data.AppSettings
import takagi.ru.monica.data.BottomNavContentTab
import takagi.ru.monica.data.quickSetupTabOrder
import takagi.ru.monica.data.quickSetupVisibleTabs
import takagi.ru.monica.ui.screens.tabIcon

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun QuickSetupDockStep(
    settings: AppSettings,
    enabled: Boolean,
    onDraggingChanged: (Boolean) -> Unit,
    onNavigationChanged: (order: List<BottomNavContentTab>, visibleTabs: List<BottomNavContentTab>) -> Unit,
) {
    val motionEnabled = LocalQuickSetupMotionEnabled.current
    val motion = LocalQuickSetupMotion.current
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
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
        userScrollEnabled = !reorderableState.isAnyItemDragging,
    ) {
        item(key = "dock_header") {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = colors.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 9.dp),
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.qs_bottom_preview),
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

        itemsIndexed(order, key = { _, tab -> tab.name }) { index, tab ->
            ReorderableItem(
                state = reorderableState,
                enabled = enabled,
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
                val moveUpLabel = stringResource(R.string.vault_overview_move_up, tabTitle)
                val moveDownLabel = stringResource(R.string.vault_overview_move_down, tabTitle)
                val dragCd = stringResource(R.string.customization_drag_handle, tabTitle)

                val subtitle = when {
                    isLastVisible -> stringResource(R.string.qs_dock_min_guard)
                    tab == BottomNavContentTab.AUTHENTICATOR && shown ->
                        listOf(stringResource(R.string.qs_dock_visible_pos, visiblePosition), stringResource(R.string.qs_includes_passkeys)).joinToString(" · ")
                    tab == BottomNavContentTab.AUTHENTICATOR ->
                        listOf(stringResource(R.string.hidden), stringResource(R.string.qs_includes_passkeys)).joinToString(" · ")
                    shown -> stringResource(R.string.qs_dock_visible_pos, visiblePosition)
                    else -> stringResource(R.string.hidden)
                }

                val rowBg by animateColorAsState(
                    targetValue = when {
                        dragging -> colors.secondaryContainer
                        shown -> colors.surfaceContainerLow
                        else -> colors.surfaceContainerLowest
                    },
                    animationSpec = if (motionEnabled) motion.fastEffectsSpec() else snap(),
                    label = "dockRowBg",
                )
                val elevation by animateDpAsState(
                    targetValue = if (dragging) 6.dp else 0.dp,
                    animationSpec = if (motionEnabled) motion.fastSpatialSpec() else snap(),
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
                            .padding(start = 10.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .toggleable(
                                    value = shown,
                                    enabled = enabled && !isLastVisible && !reorderableState.isAnyItemDragging,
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
                                .padding(horizontal = 4.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            // Morphs cleanly between scalloped Cookie6Sided (visible) and calm Circle (hidden)
                            ExpressiveMorphIconBadge(
                                icon = tabIcon(tab),
                                active = shown,
                                activePolygon = MaterialShapes.Cookie6Sided,
                                activeContainer = colors.primaryContainer,
                                activeContent = colors.onPrimaryContainer,
                                inactiveContainer = colors.surfaceContainerHigh,
                                inactiveContent = colors.onSurfaceVariant,
                                size = 38.dp,
                                iconSize = 19.dp,
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(1.dp),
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
                                enabled = enabled && !isLastVisible && !reorderableState.isAnyItemDragging,
                            )
                        }

                        // Direct drag handle + TalkBack/ADB move actions
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .testTag("quick_setup_drag_${tab.name}")
                                .semantics {
                                    contentDescription = dragCd
                                    customActions = if (enabled && !reorderableState.isAnyItemDragging) {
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
                                    enabled = enabled,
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
                    .padding(top = 6.dp)
                    .testTag("quick_setup_dock_settings"),
                shape = RoundedCornerShape(20.dp),
                color = colors.surfaceContainer,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ShapedIconBadge(
                        icon = Icons.Rounded.Settings,
                        polygon = MaterialShapes.Pentagon,
                        containerColor = colors.surfaceContainerHighest,
                        contentColor = colors.onSurfaceVariant,
                        size = 38.dp,
                        iconSize = 19.dp,
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.nav_settings),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.qs_settings_kept),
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
                text = stringResource(R.string.qs_includes_passkeys),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            )
        }
    }
}
