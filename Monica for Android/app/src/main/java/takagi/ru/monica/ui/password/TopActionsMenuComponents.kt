package takagi.ru.monica.ui.password

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorPosition
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import takagi.ru.monica.ui.haptic.hapticClick

private val TopActionsMenuPreferredWidth = 264.dp
private val TopActionsMenuContainerShape = RoundedCornerShape(28.dp)
private val TopActionsMenuRowShape = RoundedCornerShape(16.dp)
private val TopActionsMenuIconBadgeShape = RoundedCornerShape(10.dp)
private val TopActionsMenuQuickOuterCorner = 20.dp
private val TopActionsMenuQuickInnerCorner = 8.dp

/**
 * Menu action with a visible label by default. Familiar actions can opt into an icon strip;
 * fewer than three still render as labeled rows. Icon buttons keep labels for accessibility
 * and long-press tooltips.
 */
internal data class TopMenuQuickAction(
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    val testTag: String = "",
    val preferIconOnly: Boolean = false,
)

/**
 * Shared single-surface Material 3 Expressive overflow popup.
 *
 * Restores the caller's [LocalDensity], [LocalContext], [LocalConfiguration] and
 * [LocalLayoutDirection] around the entire popup surface so app interface scale (90-130%)
 * and system font scale apply uniformly to width, corner radii, padding, icons and labels
 * while still clamping to actual window bounds.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun TopActionsMenuPopup(
    expanded: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    quickActions: List<TopMenuQuickAction> = emptyList(),
    content: @Composable ColumnScope.() -> Unit,
) {
    val callerDensity = LocalDensity.current
    val callerContext = LocalContext.current
    val callerConfiguration = LocalConfiguration.current
    val callerLayoutDirection = LocalLayoutDirection.current
    val callerWindowSize = LocalWindowInfo.current.containerSize
    val iconActions = quickActions.filter { it.preferIconOnly }.takeIf { it.size >= 3 }.orEmpty()
    val labeledActions = quickActions.filter { it !in iconActions }

    val positionProvider = MenuDefaults.rememberDropdownMenuPopupPositionProvider(
        dropdownMenuAnchorPosition = MenuAnchorPosition.Below,
        offset = DpOffset(0.dp, 6.dp),
    )

    DropdownMenuPopup(
        expanded = expanded,
        onDismissRequest = onDismiss,
        popupPositionProvider = positionProvider,
        properties = PopupProperties(focusable = true),
    ) {
        val popupDensity = LocalDensity.current
        val popupConfiguration = LocalConfiguration.current
        val popupWindowSize = LocalWindowInfo.current.containerSize

        val effectiveWidthPx = when {
            callerWindowSize.width > 0 -> callerWindowSize.width
            popupWindowSize.width > 0 -> popupWindowSize.width
            else -> with(popupDensity) { popupConfiguration.screenWidthDp.dp.roundToPx() }
        }
        val effectiveHeightPx = when {
            callerWindowSize.height > 0 -> callerWindowSize.height
            popupWindowSize.height > 0 -> popupWindowSize.height
            else -> with(popupDensity) { popupConfiguration.screenHeightDp.dp.roundToPx() }
        }

        val horizontalMarginPx = with(popupDensity) { 16.dp.roundToPx() }
        val verticalMarginPx = maxOf(
            with(popupDensity) { 96.dp.roundToPx() },
            with(callerDensity) { 96.dp.roundToPx() },
        )
        val minExtentPx = with(popupDensity) { 120.dp.roundToPx() }

        val maxAvailableWidth = with(callerDensity) {
            (effectiveWidthPx - horizontalMarginPx)
                .coerceAtLeast(minExtentPx.coerceAtMost(effectiveWidthPx))
                .toDp()
        }
        val maxAvailableHeight = with(callerDensity) {
            (effectiveHeightPx - verticalMarginPx)
                .coerceAtLeast(minExtentPx.coerceAtMost(effectiveHeightPx))
                .toDp()
        }
        val menuWidth = TopActionsMenuPreferredWidth.coerceAtMost(maxAvailableWidth)

        CompositionLocalProvider(
            LocalDensity provides callerDensity,
            LocalContext provides callerContext,
            LocalConfiguration provides callerConfiguration,
            LocalLayoutDirection provides callerLayoutDirection,
        ) {
            Surface(
                shape = TopActionsMenuContainerShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                tonalElevation = 0.dp,
                shadowElevation = 6.dp,
                border = BorderStroke(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.36f),
                ),
                modifier = modifier
                    .width(menuWidth)
                    .heightIn(max = maxAvailableHeight),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (iconActions.isNotEmpty()) {
                        TopActionsQuickStrip(
                            actions = iconActions,
                            onDismiss = onDismiss,
                        )
                        TopActionsMenuDivider()
                    }
                    labeledActions.forEach { action ->
                        TopActionsMenuItem(
                            text = { Text(action.label) },
                            leadingIcon = { Icon(action.icon, contentDescription = null) },
                            onClick = { onDismiss(); action.onClick() },
                            enabled = action.enabled,
                            modifier = if (action.testTag.isNotBlank()) Modifier.testTag(action.testTag) else Modifier,
                        )
                    }
                    content()
                }
            }
        }
    }
}

private fun topMenuQuickActionShape(index: Int, count: Int): Shape = when {
    count <= 1 -> RoundedCornerShape(TopActionsMenuQuickOuterCorner)
    index == 0 -> RoundedCornerShape(
        topStart = TopActionsMenuQuickOuterCorner,
        bottomStart = TopActionsMenuQuickOuterCorner,
        topEnd = TopActionsMenuQuickInnerCorner,
        bottomEnd = TopActionsMenuQuickInnerCorner,
    )
    index == count - 1 -> RoundedCornerShape(
        topStart = TopActionsMenuQuickInnerCorner,
        bottomStart = TopActionsMenuQuickInnerCorner,
        topEnd = TopActionsMenuQuickOuterCorner,
        bottomEnd = TopActionsMenuQuickOuterCorner,
    )
    else -> RoundedCornerShape(TopActionsMenuQuickInnerCorner)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TopActionsQuickStrip(
    actions: List<TopMenuQuickAction>,
    onDismiss: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        actions.forEachIndexed { index, action ->
            val shape = topMenuQuickActionShape(index = index, count = actions.size)
            // TooltipBox applies its modifier to an internal anchor. Keep the weight on
            // a direct Row child so every action receives its share of the menu width.
            Box(modifier = Modifier.weight(1f)) {
                TooltipBox(
                    positionProvider = TooltipDefaults.rememberTooltipPositionProvider(
                        TooltipAnchorPosition.Above,
                    ),
                    tooltip = {
                        PlainTooltip {
                            Text(action.label)
                        }
                    },
                    state = rememberTooltipState(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    FilledTonalIconButton(
                        onClick = hapticClick {
                            onDismiss()
                            action.onClick()
                        },
                        enabled = action.enabled,
                        shape = shape,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .then(
                                if (action.testTag.isNotBlank()) Modifier.testTag(action.testTag)
                                else Modifier
                            ),
                    ) {
                        Icon(
                            imageVector = action.icon,
                            contentDescription = action.label,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Subtle internal divider separating logical action sections inside the same popup surface.
 */
@Composable
internal fun TopActionsMenuDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f),
    )
}

/**
 * In-container vertical section helper for grouping related rows without detaching them into
 * separate floating surfaces.
 */
@Composable
internal fun TopActionsMenuGroup(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        content = content,
    )
}

/**
 * Slot-compatible Material 3 Expressive menu row for use inside [TopActionsMenuPopup].
 * Preserves caller text, leading/trailing slots, progress indicators, enabled state and test tags.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun TopActionsMenuItem(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    enabled: Boolean = true,
    destructive: Boolean = false,
) {
    val contentColor = if (destructive) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val trailingColor = if (destructive) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val iconBadgeContainer = if (destructive) {
        MaterialTheme.colorScheme.error.copy(alpha = if (enabled) 0.14f else 0.06f)
    } else {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = if (enabled) 0.85f else 0.38f)
    }
    val iconBadgeContent = if (destructive) {
        MaterialTheme.colorScheme.error.copy(alpha = if (enabled) 1f else 0.38f)
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = if (enabled) 1f else 0.38f)
    }

    val containerModifier = if (destructive) {
        Modifier
            .fillMaxWidth()
            .clip(TopActionsMenuRowShape)
            .background(
                MaterialTheme.colorScheme.errorContainer.copy(
                    alpha = if (enabled) 0.42f else 0.2f
                )
            )
    } else {
        Modifier.fillMaxWidth()
    }

    Box(modifier = containerModifier) {
        DropdownMenuItem(
            text = {
                ProvideTextStyle(
                    MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = if (destructive) FontWeight.Medium else FontWeight.Normal,
                    )
                ) {
                    text()
                }
            },
            onClick = hapticClick(onClick),
            shape = TopActionsMenuRowShape,
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            leadingIcon = leadingIcon?.let { icon ->
                {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(TopActionsMenuIconBadgeShape)
                            .background(iconBadgeContainer)
                            .padding(7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CompositionLocalProvider(LocalContentColor provides iconBadgeContent) {
                            icon()
                        }
                    }
                }
            },
            trailingContent = trailingIcon,
            enabled = enabled,
            colors = MenuDefaults.itemColors(
                textColor = contentColor,
                leadingIconColor = iconBadgeContent,
                trailingIconColor = trailingColor,
            ),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        )
    }
}
