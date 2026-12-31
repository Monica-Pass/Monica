package takagi.ru.monica.ui.screens

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import takagi.ru.monica.R
import takagi.ru.monica.ui.components.FieldMenuAction
import takagi.ru.monica.ui.components.TouchFieldMenu

/** Action labels never hold key material. Callers retain disclosure and export policy. */
internal data class GeneratorKeyAction(
    @StringRes val label: Int,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

/** Public operations, private operations, then optional entry creation. */
@Composable
internal fun GeneratorKeyActionMenu(
    menu: GeneratorResultMenuState,
    groups: List<List<GeneratorKeyAction>>,
    tag: String,
) {
    val anchor = menu.anchor ?: return
    TouchFieldMenu(
        anchor = anchor,
        title = stringResource(R.string.more_options),
        groups = groups.map { group ->
            group.map { action ->
                FieldMenuAction(
                    id = action.label.toString(),
                    label = stringResource(action.label),
                    icon = action.icon,
                    onClick = { menu.lock.dispatchIfCurrent(action.onClick) },
                )
            }
        },
        onDismiss = menu::dismiss,
        popupTestTag = tag,
    )
}
