package takagi.ru.monica.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp

/** Action labels never hold key material. Callers retain disclosure and export policy. */
internal data class GeneratorKeyAction(
    @StringRes val label: Int,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

/** Public operations, private operations, then optional entry creation. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun GeneratorKeyActionMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    groups: List<List<GeneratorKeyAction>>,
    tag: String,
) {
    val visibleGroups = groups.filter { it.isNotEmpty() }
    val density = LocalDensity.current
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val availableWidth = (configuration.screenWidthDp.dp - 24.dp).coerceAtLeast(120.dp)
    val menuWidth = (configuration.screenWidthDp * .82f).dp.coerceIn(244.dp, 336.dp)
        .coerceAtMost(availableWidth)
    val position = MenuDefaults.rememberDropdownMenuPopupPositionProvider(
        dropdownMenuAnchorPosition = MenuAnchorPosition.Below,
        offset = DpOffset(0.dp, 2.dp),
    )
    DropdownMenuPopup(expanded = expanded, onDismissRequest = onDismiss, popupPositionProvider = position) {
        val popupDensity = LocalDensity.current
        val maxHeight = with(density) {
            with(popupDensity) { (LocalConfiguration.current.screenHeightDp.dp - 96.dp).coerceAtLeast(120.dp).toPx() }.toDp()
        }
        CompositionLocalProvider(LocalDensity provides density, LocalContext provides context,
            LocalConfiguration provides configuration) {
            Column(Modifier.width(menuWidth).heightIn(max = maxHeight)
                .verticalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 4.dp).testTag(tag)) {
                visibleGroups.forEachIndexed { groupIndex, actions ->
                    if (groupIndex > 0) Spacer(Modifier.height(2.dp))
                    DropdownMenuGroup(
                        shapes = MenuDefaults.groupShape(index = groupIndex, count = visibleGroups.size),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        tonalElevation = 0.dp, shadowElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        actions.forEachIndexed { index, action ->
                            DropdownMenuItem(
                                onClick = { onDismiss(); action.onClick() },
                                text = { Text(stringResource(action.label), style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium) },
                                shape = when {
                                    actions.size == 1 -> MenuDefaults.standaloneItemShape
                                    index == 0 -> MenuDefaults.leadingItemShape
                                    index == actions.lastIndex -> MenuDefaults.trailingItemShape
                                    else -> MenuDefaults.middleItemShape
                                },
                                leadingIcon = {
                                    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer) {
                                        Icon(action.icon, contentDescription = null, modifier = Modifier.padding(8.dp).size(20.dp))
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
