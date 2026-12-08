package design.monica.details.fieldmenu

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp

@Immutable
data class PreviewFieldAction(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val supporting: String? = null,
)

private val MenuContainerCorner = 24.dp
private val MenuContainerPadding = 8.dp
private val GroupSpacing = 10.dp
private val ItemSpacing = 2.dp
private val ItemOuterCorner = 16.dp
private val ItemInnerCorner = 4.dp
private val ItemPressedOuterCorner = 12.dp
private val ItemPressedInnerCorner = 10.dp
private val ItemMinHeight = 52.dp
private val ItemHorizontalPadding = 12.dp
private val ItemVerticalPadding = 10.dp
private val IconBadgeSize = 36.dp
private val IconBadgeCorner = 12.dp
private val IconGlyphSize = 20.dp
private val IconTextGap = 12.dp
private val LabelSupportingGap = 2.dp

/**
 * Material 3 Expressive popup content for password and TOTP field actions.
 *
 * Uses a floating tonal tray containing segmented action groups with expressive
 * grouped corner geometry, pressed-state corner morphing, and native Material 3
 * ripple. Hosts a single vertical scroll area constrained by [modifier].
 */
@Composable
fun FieldActionsMenuContent(
    groups: List<List<PreviewFieldAction>>,
    onAction: (PreviewFieldAction) -> Unit,
    modifier: Modifier = Modifier,
    motionEnabled: Boolean = true,
) {
    val visibleGroups = remember(groups) {
        groups.filter { it.isNotEmpty() }
    }
    val scrollState = rememberScrollState()

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(MenuContainerCorner),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 2.dp,
        shadowElevation = 6.dp,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(MenuContainerPadding),
            verticalArrangement = Arrangement.spacedBy(GroupSpacing),
        ) {
            visibleGroups.forEach { group ->
                FieldActionGroup(
                    actions = group,
                    onAction = onAction,
                    motionEnabled = motionEnabled,
                )
            }
        }
    }
}

@Composable
private fun FieldActionGroup(
    actions: List<PreviewFieldAction>,
    onAction: (PreviewFieldAction) -> Unit,
    motionEnabled: Boolean,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(ItemSpacing),
    ) {
        val lastIndex = actions.lastIndex
        actions.forEachIndexed { index, action ->
            FieldActionRow(
                action = action,
                isFirst = index == 0,
                isLast = index == lastIndex,
                motionEnabled = motionEnabled,
                onClick = { onAction(action) },
            )
        }
    }
}

@Composable
private fun FieldActionRow(
    action: PreviewFieldAction,
    isFirst: Boolean,
    isLast: Boolean,
    motionEnabled: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val topCorner by animateDpAsState(
        targetValue = when {
            isPressed && isFirst -> ItemPressedOuterCorner
            isPressed -> ItemPressedInnerCorner
            isFirst -> ItemOuterCorner
            else -> ItemInnerCorner
        },
        animationSpec = if (motionEnabled) spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ) else snap(),
        label = "fieldMenuTopCorner",
    )
    val bottomCorner by animateDpAsState(
        targetValue = when {
            isPressed && isLast -> ItemPressedOuterCorner
            isPressed -> ItemPressedInnerCorner
            isLast -> ItemOuterCorner
            else -> ItemInnerCorner
        },
        animationSpec = if (motionEnabled) spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ) else snap(),
        label = "fieldMenuBottomCorner",
    )

    val rowShape = RoundedCornerShape(
        topStart = topCorner,
        topEnd = topCorner,
        bottomStart = bottomCorner,
        bottomEnd = bottomCorner,
    )

    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("field_menu_action_${action.id}")
            .semantics { role = Role.Button },
        shape = rowShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        interactionSource = interactionSource,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = ItemMinHeight)
                .padding(
                    horizontal = ItemHorizontalPadding,
                    vertical = ItemVerticalPadding,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(IconTextGap),
        ) {
            Surface(
                modifier = Modifier.size(IconBadgeSize),
                shape = RoundedCornerShape(IconBadgeCorner),
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = action.icon,
                        contentDescription = null,
                        modifier = Modifier.size(IconGlyphSize),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(LabelSupportingGap),
            ) {
                Text(
                    text = action.label,
                    style = MaterialTheme.typography.titleSmall.copy(textDirection = TextDirection.ContentOrLtr),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val supportingText = action.supporting?.takeIf { it.isNotBlank() }
                if (supportingText != null) {
                    Text(
                        text = supportingText,
                        style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.ContentOrLtr),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
