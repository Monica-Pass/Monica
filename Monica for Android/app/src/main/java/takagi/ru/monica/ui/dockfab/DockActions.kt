package takagi.ru.monica.ui.dockfab

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import takagi.ru.monica.R
import takagi.ru.monica.data.DockEntry
import takagi.ru.monica.ui.haptic.hapticClick
import takagi.ru.monica.ui.main.navigation.fullLabelRes
import takagi.ru.monica.ui.main.navigation.toBottomNavItem
import takagi.ru.monica.ui.screens.rememberSearchImeBottom
import kotlin.math.roundToInt

internal val DockEntry.icon get() = when (this) {
    DockEntry.STEAM_REFRESH -> Icons.Default.Refresh
    DockEntry.SEARCH -> Icons.Default.Search
    DockEntry.TOP -> Icons.Default.KeyboardArrowUp
    DockEntry.RECENT -> Icons.Default.History
    else -> tab.toBottomNavItem().icon
}

internal val DockEntry.label get() = when (this) {
    DockEntry.STEAM_REFRESH -> R.string.refresh
    DockEntry.SEARCH -> R.string.search
    DockEntry.TOP -> R.string.back_to_top
    DockEntry.RECENT -> R.string.password_quick_access_title
    else -> tab.toBottomNavItem().fullLabelRes()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Modifier.aboveSearchKeyboard(
    expanded: Boolean,
    endOffset: Dp,
    ime: WindowInsets = WindowInsets.ime,
    source: WindowInsets = WindowInsets.imeAnimationSource,
    target: WindowInsets = WindowInsets.imeAnimationTarget,
): Modifier {
    val imeBottom = rememberSearchImeBottom(expanded, ime)
    return layout { measurable, constraints ->
        val button = measurable.measure(constraints)
        val density = this
        val gap = 12.dp.roundToPx()
        layout(button.width, button.height) {
            // Measure from the fixed slot so page padding and the Dock are counted only once.
            val anchor = coordinates
            val keyboard = imeBottom.value
            if (anchor == null || keyboard == 0) {
                button.placeRelative(0, 0)
            } else {
                val bottom = anchor.positionInRoot().y.roundToInt() + button.height
                val clearance = anchor.findRootCoordinates().size.height - bottom - gap
                val lift = (keyboard - clearance).coerceAtLeast(0)
                // Use the same travel fraction in both directions, including interactive IME drags.
                val fullHeight = maxOf(keyboard, source.getBottom(density), target.getBottom(density))
                val progress = lift.toFloat() / (fullHeight - clearance).coerceAtLeast(1)
                val travel = if (endOffset.isSpecified) {
                    endOffset.roundToPx()
                } else {
                    // The side slot starts its Row, whose primary action may expand or disappear.
                    (anchor.parentLayoutCoordinates?.size?.width ?: button.width) - button.width
                }
                button.placeRelative((travel * progress).roundToInt(), -lift)
            }
        }
    }
}

@Composable
internal fun DockAction(entry: DockEntry, searchEndOffset: Dp = 0.dp, onClick: () -> Unit) {
    val search = if (entry == DockEntry.SEARCH) LocalDockSearch.current?.binding ?: return else null
    val close = search?.expanded?.value == true
    val position = if (search != null) Modifier.aboveSearchKeyboard(close, searchEndOffset) else Modifier
    SmallFloatingActionButton(
        onClick = hapticClick(search?.toggle?.value ?: onClick),
        modifier = position.testTag("shortcut_${entry.name}"),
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
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        slots.getOrNull(1)?.let { DockAction(it) { onNavigate(it) } }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            slots.getOrNull(0)?.let { entry ->
                DockAction(entry, searchEndOffset = Dp.Unspecified) { onNavigate(entry) }
            }
            primary()
        }
    }
}
