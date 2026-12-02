package takagi.ru.monica.ui.cardwallet

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import takagi.ru.monica.ui.animation.HighRefreshDuringMotion
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled

@Composable
internal fun WalletSelectionSectionHeader(
    entry: WalletStackListEntry.SelectionHeader,
    selectedIds: Set<Long>,
    onToggleSelection: () -> Unit,
    onManageStack: () -> Unit,
    modifier: Modifier = Modifier,
    onToggleExpanded: (() -> Unit)? = null
) {
    if (entry.stack == null || !LocalExpansionAnimationsEnabled.current) {
        WalletSelectionHeaderContent(entry, selectedIds, onToggleSelection, onManageStack, modifier, onToggleExpanded)
        return
    }
    val disclosure = updateTransition(entry.collapsed, label = "wallet stack disclosure")
    HighRefreshDuringMotion(disclosure.currentState != disclosure.targetState || disclosure.isRunning)
    disclosure.AnimatedContent(
        modifier = modifier.testTag("wallet_selection_transition_${entry.stack.id}"),
        contentAlignment = Alignment.TopStart,
        transitionSpec = {
            (fadeIn(tween(200)) togetherWith fadeOut(tween(140))).using(
                SizeTransform { _, _ -> tween(260) }
            )
        }
    ) { collapsed ->
        WalletSelectionHeaderContent(
            entry.copy(collapsed = collapsed), selectedIds, onToggleSelection, onManageStack,
            Modifier, onToggleExpanded
        )
    }
}

@Composable
private fun WalletSelectionHeaderContent(
    entry: WalletStackListEntry.SelectionHeader,
    selectedIds: Set<Long>,
    onToggleSelection: () -> Unit,
    onManageStack: () -> Unit,
    modifier: Modifier,
    onToggleExpanded: (() -> Unit)?
) {
    if (entry.collapsed && entry.stack != null && entry.cards.isNotEmpty()) {
        WalletCollapsedSelectionStack(entry, selectedIds, onToggleSelection, onManageStack, modifier, onToggleExpanded)
        return
    }
    val selectedCount = entry.cards.count { it.id in selectedIds }
    val selectionState = when (selectedCount) {
        0 -> ToggleableState.Off
        entry.cards.size -> ToggleableState.On
        else -> ToggleableState.Indeterminate
    }
    val title = if (entry.stack == null) {
        stringResource(R.string.wallet_selection_unstacked)
    } else {
        val coverTitle = entry.cover?.item?.title?.takeIf { it.isNotBlank() }
        if (coverTitle != null) stringResource(R.string.wallet_selection_stack_title, coverTitle)
        else stringResource(R.string.wallet_stack_default_name)
    }
    val shape = if (entry.stack != null && !entry.collapsed) {
        RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    } else RoundedCornerShape(24.dp)
    val selectionInteraction = remember { MutableInteractionSource() }
    val expansionDescription = stringResource(
        if (entry.collapsed) R.string.wallet_selection_expand_stack else R.string.wallet_selection_collapse_stack
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag("wallet_selection_header_${entry.stack?.id ?: "unstacked"}")
            .then(if (entry.stack != null) Modifier.semantics { stateDescription = expansionDescription } else Modifier)
            .clip(shape)
            .background(if (entry.stack != null) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent)
            .triStateToggleable(
                state = selectionState,
                interactionSource = selectionInteraction,
                indication = null,
                role = Role.Checkbox,
                onClick = onToggleSelection
            )
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            // Keep feedback on the checkbox so the header and card frames remain one surface.
            Modifier.size(48.dp)
                .testTag("wallet_selection_checkbox_${entry.stack?.id ?: "unstacked"}")
                .clip(CircleShape)
                .indication(selectionInteraction, ripple(bounded = false, radius = 24.dp)),
            contentAlignment = Alignment.Center
        ) {
            TriStateCheckbox(state = selectionState, onClick = null)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = title,
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(
                    if (entry.stack != null && entry.cards.size < entry.stack.memberIds.size) {
                        R.string.wallet_selection_visible_group_count
                    } else R.string.wallet_selection_group_count,
                    selectedCount,
                    entry.cards.size
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (entry.stack != null) {
            if (onToggleExpanded != null) {
                FilledTonalIconButton(
                    onClick = onToggleExpanded,
                    modifier = Modifier.testTag("wallet_selection_expand_${entry.stack.id}")
                ) {
                    Icon(
                        if (entry.collapsed) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                        expansionDescription
                    )
                }
            }
            IconButton(
                onClick = onManageStack,
                modifier = Modifier.testTag("wallet_selection_manage_${entry.stack.id}")
            ) {
                Icon(Icons.Default.MoreVert, stringResource(R.string.wallet_stack_manage))
            }
        }
    }
}

/** Use the identical artwork and aspect ratio as a normal closed stack, without backplates. */
@Composable
private fun WalletCollapsedSelectionStack(
    entry: WalletStackListEntry.SelectionHeader,
    selectedIds: Set<Long>,
    onToggleSelection: () -> Unit,
    onManageStack: () -> Unit,
    modifier: Modifier,
    onToggleExpanded: (() -> Unit)?
) {
    val stack = requireNotNull(entry.stack)
    val selectedCount = entry.cards.count { it.id in selectedIds }
    val state = when (selectedCount) {
        0 -> ToggleableState.Off
        entry.cards.size -> ToggleableState.On
        else -> ToggleableState.Indeterminate
    }
    val description = stringResource(
        if (entry.cards.size < stack.memberIds.size) R.string.wallet_selection_visible_group_count
        else R.string.wallet_selection_group_count, selectedCount, entry.cards.size
    )
    WalletStackCard(
        entry = WalletStackListEntry.Stack(stack, entry.cards),
        onClick = onToggleSelection, onLongClick = {}, onManage = null, onCoverBounds = {},
        showBackplates = false,
        modifier = modifier.testTag("wallet_selection_header_${stack.id}")
            .semantics { stateDescription = description }
            .triStateToggleable(state = state, role = Role.Checkbox, onClick = onToggleSelection),
        selectionControls = {
            Row(Modifier.align(Alignment.TopEnd).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onManageStack, modifier = Modifier.testTag("wallet_selection_manage_${stack.id}")) {
                            Icon(Icons.Default.MoreVert, stringResource(R.string.wallet_stack_manage))
                        }
                        Text("$selectedCount / ${entry.cards.size}", style = MaterialTheme.typography.labelMedium)
                        if (onToggleExpanded != null) IconButton(
                            onClick = onToggleExpanded,
                            modifier = Modifier.testTag("wallet_selection_expand_${stack.id}")
                        ) { Icon(Icons.Default.KeyboardArrowDown, stringResource(R.string.wallet_selection_expand_stack)) }
                        Box(Modifier.size(48.dp).testTag("wallet_selection_checkbox_${stack.id}"), contentAlignment = Alignment.Center) {
                            TriStateCheckbox(state, onClick = null)
                        }
                    }
                }
            }
        }
    )
}

/** Separate lazy rows share one surface so even long stacks keep a visible boundary. */
@Composable
internal fun WalletSelectionCardFrame(
    entry: WalletStackListEntry.Single,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val grouped = entry.selectionStackId != null
    if (!grouped) {
        Box(modifier) { content() }
        return
    }
    val shape = if (entry.isLastInSelectionStack) {
        RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)
    } else RectangleShape
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = if (entry.isLastInSelectionStack) 20.dp else 0.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 10.dp)
            .padding(bottom = if (entry.isLastInSelectionStack) 4.dp else 0.dp)
    ) {
        content()
    }
}
