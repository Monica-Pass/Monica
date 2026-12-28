package takagi.ru.monica.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import takagi.ru.monica.ui.components.MonicaFilterMenu

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun PasswordFilterPanel(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    bottomSheet: Boolean = false,
    content: @Composable () -> Unit,
) {
    if (bottomSheet) {
        if (expanded) takagi.ru.monica.ui.components.MonicaModalBottomSheet(onDismissRequest) { content() }
        return
    }
    MonicaFilterMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        contentTag = "password_filter_panel",
        maxWidth = 256.dp,
        frameTag = "password_filter_menu_frame",
        content = content,
    )
}
