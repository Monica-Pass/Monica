package takagi.ru.monica.ui.dockfab

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.data.DockEntry
import takagi.ru.monica.ui.main.navigation.fullLabelRes
import takagi.ru.monica.ui.main.navigation.toBottomNavItem

internal val DockEntry.icon get() = when (this) {
    DockEntry.SEARCH -> Icons.Default.Search
    DockEntry.TOP -> Icons.Default.KeyboardArrowUp
    DockEntry.RECENT -> Icons.Default.History
    else -> tab.toBottomNavItem().icon
}

internal val DockEntry.label get() = when (this) {
    DockEntry.SEARCH -> R.string.search
    DockEntry.TOP -> R.string.back_to_top
    DockEntry.RECENT -> R.string.password_quick_access_title
    else -> tab.toBottomNavItem().fullLabelRes()
}

@Composable
internal fun DockAction(entry: DockEntry, onClick: () -> Unit) {
    val search = if (entry == DockEntry.SEARCH) LocalDockSearch.current?.binding ?: return else null
    val close = search?.expanded?.value == true
    SmallFloatingActionButton(
        onClick = search?.toggle?.value ?: onClick,
        modifier = Modifier.testTag("shortcut_${entry.name}"),
        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
    ) {
        Icon(
            if (close) Icons.Default.Close else entry.icon,
            stringResource(if (close) R.string.topbar_close_search else entry.label),
        )
    }
}

/** Place shortcuts relative to the actual width of a page-specific main button. */
@Composable
internal fun DockActionGroup(
    slots: List<DockEntry?>,
    onNavigate: (DockEntry) -> Unit,
    primary: @Composable () -> Unit,
) {
    Column(
        modifier = if (LocalDockSearch.current?.expanded == true) Modifier.imePadding() else Modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        slots.getOrNull(1)?.let { DockAction(it) { onNavigate(it) } }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            slots.getOrNull(0)?.let { DockAction(it) { onNavigate(it) } }
            primary()
        }
    }
}
