package takagi.ru.monica.ui.cardwallet

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LayersClear
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import takagi.ru.monica.R
import takagi.ru.monica.data.WalletStack
import takagi.ru.monica.ui.components.localExpressiveMotionEnabled
import takagi.ru.monica.ui.components.BlurredDialogSurface
import takagi.ru.monica.ui.components.directReorderShape
import takagi.ru.monica.ui.components.rememberDirectReorderScroller
import takagi.ru.monica.ui.haptic.rememberHapticFeedback

/** Membership and order stay in a saveable draft until the caller successfully saves. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun WalletStackManageDialog(
    stack: WalletStack,
    cardsById: Map<Long, WalletListItem>,
    saving: Boolean,
    onSave: (List<Long>) -> Unit,
    onDissolve: () -> Unit,
    onDismiss: () -> Unit
) {
    var memberIds by rememberSaveable(stack.id) { mutableStateOf(stack.memberIds) }
    var draggedId by remember(stack.id) { mutableStateOf<Long?>(null) }
    val reducedMotion = !localExpressiveMotionEnabled()
    val feedback = rememberHapticFeedback()
    val list = rememberLazyListState()
    val title = stringResource(R.string.wallet_stack_manage)
    val moveUp = stringResource(R.string.move_up)
    val moveDown = stringResource(R.string.move_down)
    fun move(id: Long, toId: Long): Boolean {
        val from = memberIds.indexOf(id)
        val to = memberIds.indexOf(toId)
        if (saving || from < 0 || to < 0 || from == to) return false
        memberIds = memberIds.toMutableList().apply { add(to, removeAt(from)) }
        feedback.performLightClick()
        return true
    }
    val reorder = rememberReorderableLazyListState(list, scroller = rememberDirectReorderScroller(list)) { from, to ->
        // Header/footer keys are deliberately excluded from the editable membership.
        val fromId = from.key as? Long
        val toId = to.key as? Long
        if (fromId != null && toId != null) move(fromId, toId)
    }
    BlurredDialogSurface(
        onDismiss = { if (!saving) onDismiss() },
        modifier = Modifier.testTag("wallet_stack_manage_dialog").semantics { paneTitle = title }
    ) {
        Column(Modifier.heightIn(max = 640.dp)) {
            LazyColumn(
                state = list,
                modifier = Modifier.weight(1f, fill = false).testTag("wallet_stack_members"),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                item("header") {
                    Column(Modifier.padding(bottom = 17.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Surface(Modifier.size(48.dp), shape = MaterialShapes.Sunny.toShape(),
                                color = MaterialTheme.colorScheme.primaryContainer) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Outlined.Layers, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                }
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                                Text(stringResource(R.string.wallet_stack_count, memberIds.size),
                                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        Text(stringResource(R.string.wallet_stack_manage_hint), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                itemsIndexed(memberIds, key = { _, id -> id }) { index, id ->
                    val card = cardsById[id]
                    val shape = directReorderShape(index, memberIds.size, memberIds.indexOf(draggedId).takeIf { it >= 0 })
                    ReorderableItem(reorder, id,
                        animateItemModifier = if (reducedMotion) Modifier else Modifier.animateItem()) { dragging ->
                        val elevation by animateDpAsState(if (dragging) 8.dp else 0.dp,
                            if (reducedMotion) snap() else tween(160), label = "stackRowElevation")
                        val startDrag: (androidx.compose.ui.geometry.Offset) -> Unit = {
                            draggedId = id
                            feedback.performLongPress()
                        }
                        val stopDrag = { draggedId = null; feedback.performLightClick() }
                        Surface(
                            modifier = Modifier.fillMaxWidth().testTag("wallet_stack_member_$id")
                                .longPressDraggableHandle(enabled = !saving, onDragStarted = startDrag, onDragStopped = stopDrag)
                                .semantics(mergeDescendants = true) {
                                    customActions = if (saving) emptyList() else buildList {
                                        if (index > 0) add(CustomAccessibilityAction(moveUp) { move(id, memberIds[index - 1]) })
                                        if (index < memberIds.lastIndex) add(CustomAccessibilityAction(moveDown) { move(id, memberIds[index + 1]) })
                                    }
                                },
                            shape = shape,
                            color = if (dragging) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
                            shadowElevation = elevation
                        ) {
                            Row(Modifier.heightIn(min = 72.dp).padding(start = 16.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Icon(when (card?.type) {
                                    WalletListItemType.DOCUMENT -> Icons.Outlined.Badge
                                    WalletListItemType.BILLING_ADDRESS -> Icons.Outlined.Home
                                    else -> Icons.Outlined.CreditCard
                                }, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
                                Text(card?.item?.title ?: stringResource(R.string.wallet_stack_unavailable_card),
                                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 14.dp),
                                    style = MaterialTheme.typography.titleSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                Box(Modifier.size(48.dp).testTag("wallet_stack_drag_$id")
                                    .draggableHandle(enabled = !saving, onDragStarted = startDrag, onDragStopped = stopDrag),
                                    contentAlignment = Alignment.Center) {
                                    Icon(Icons.Outlined.DragIndicator, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { if (!saving) memberIds = memberIds - id }, enabled = !saving,
                                    modifier = Modifier.testTag("wallet_stack_remove_$id")) {
                                    Icon(Icons.Outlined.Close, stringResource(R.string.wallet_stack_remove_card), Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }
                item("actions") {
                    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (memberIds.size < 2) {
                            Text(stringResource(R.string.wallet_stack_single_hint), modifier = Modifier.testTag("wallet_stack_single_hint"),
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { if (!saving) onDissolve() }, enabled = !saving,
                            modifier = Modifier.testTag("wallet_stack_dissolve")) {
                            Icon(Icons.Outlined.LayersClear, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.wallet_stack_dissolve))
                        }
                    }
                }
            }
            FlowRow(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { if (!saving) onDismiss() }, enabled = !saving,
                    modifier = Modifier.testTag("wallet_stack_cancel")) { Text(stringResource(R.string.cancel)) }
                Button(onClick = { if (!saving) onSave(memberIds) }, enabled = !saving,
                    modifier = Modifier.testTag("wallet_stack_save")) { Text(stringResource(R.string.save)) }
            }
        }
    }
}
