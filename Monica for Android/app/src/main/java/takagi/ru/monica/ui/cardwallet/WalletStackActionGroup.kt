package takagi.ru.monica.ui.cardwallet

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.ui.common.selection.selectionModeProgress
import takagi.ru.monica.ui.common.selection.selectionRotation
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.haptic.hapticClick

/** Both modes share the surface. Its trailing edge stays anchored to the cover. */
@Composable
internal fun WalletStackActionGroup(
    stackId: String,
    cardCount: Int,
    selectedCount: Int?,
    onManage: (() -> Unit)?,
    onExpand: (() -> Unit)?,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val selecting = selectedCount != null
    val animate = LocalExpansionAnimationsEnabled.current
    val progress = selectionModeProgress(selecting)
    val colors = MaterialTheme.colorScheme
    val container by animateColorAsState(
        if (selecting) colors.secondaryContainer else colors.surfaceContainerHigh,
        animationSpec = if (animate) spring(stiffness = 510f) else snap(),
        label = "stack actions"
    )
    Surface(
        modifier = modifier.testTag("wallet_stack_controls"),
        shape = CircleShape,
        color = container,
        contentColor = if (selecting) colors.onSecondaryContainer else colors.onSurface,
        shadowElevation = 2.dp
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AnimatedContent(
                targetState = selectedCount,
                contentKey = { it != null },
                contentAlignment = Alignment.CenterEnd,
                modifier = Modifier.weight(1f, fill = false),
                transitionSpec = {
                    (fadeIn(if (animate) tween(115, 45) else snap()) togetherWith
                        fadeOut(if (animate) tween(85) else snap())).using(
                        SizeTransform { _, _ ->
                            if (animate) spring(dampingRatio = .92f, stiffness = 510f) else snap()
                        }
                    )
                },
                label = "stack count and actions"
            ) { count ->
                val active = (count != null) == selecting
                Row(
                    modifier = if (active) Modifier else Modifier.clearAndSetSemantics {},
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (count == null) {
                        Icon(Icons.Default.Layers, null, Modifier.padding(start = 12.dp).size(16.dp),
                            tint = colors.primary)
                    } else if (onManage != null) {
                        IconButton(
                            onClick = onManage, enabled = enabled && active,
                            modifier = Modifier.testTag("wallet_selection_manage_$stackId")
                        ) {
                            Icon(Icons.Default.MoreVert, stringResource(R.string.wallet_stack_manage))
                        }
                    }
                    Text(
                        text = if (count == null) stringResource(R.string.wallet_stack_count, cardCount)
                            else "$count / $cardCount",
                        modifier = Modifier.weight(1f, fill = false).padding(
                            start = 6.dp, end = if (onManage == null) 12.dp else 6.dp
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (count != null && onExpand != null) {
                        IconButton(
                            onClick = hapticClick(onExpand), enabled = enabled && active,
                            modifier = Modifier.testTag("wallet_selection_expand_$stackId")
                        ) {
                            Icon(Icons.Default.KeyboardArrowDown, stringResource(R.string.wallet_selection_expand_stack),
                                Modifier.graphicsLayer { rotationZ = -90f * (1f - progress.value) })
                        }
                    }
                }
            }
            if (onManage != null || selecting) {
                val showCheck by remember(progress) { derivedStateOf { progress.value > 0f } }
                val showMenu by remember(progress) { derivedStateOf { progress.value < 1f } }
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    if (!selecting && onManage != null) {
                        IconButton(
                            onClick = onManage, enabled = enabled,
                            modifier = Modifier.testTag("wallet_stack_manage")
                        ) {
                            Icon(Icons.Default.MoreVert, stringResource(R.string.wallet_stack_manage),
                                Modifier.selectionRotation(progress, checkbox = false))
                        }
                    } else if (showMenu && onManage != null) {
                        Icon(Icons.Default.MoreVert, null, Modifier.selectionRotation(progress, checkbox = false))
                    }
                    if (selecting || showCheck) {
                        Box(
                            Modifier.size(48.dp).testTag("wallet_selection_checkbox_$stackId"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                Modifier.size(40.dp).selectionRotation(progress, checkbox = true)
                                    .background(colors.primaryContainer, RoundedCornerShape(16.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                TriStateCheckbox(
                                    state = walletGroupSelectionState(selectedCount ?: 0, cardCount),
                                    onClick = null
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
