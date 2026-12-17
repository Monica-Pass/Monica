package takagi.ru.monica.ui.dockfab

import androidx.compose.runtime.*

/** A page owns its search state. The shortcut only forwards clicks to the visible top bar. */
internal class DockSearch {
    class Binding(val expanded: State<Boolean>, val toggle: State<() -> Unit>)
    var binding by mutableStateOf<Binding?>(null)
    val expanded get() = binding?.expanded?.value == true
}

internal val LocalDockSearch = compositionLocalOf<DockSearch?> { null }

@Composable
internal fun DockSearchProvider(tabKey: String, enabled: Boolean, content: @Composable () -> Unit) {
    val search = remember(tabKey, enabled) { if (enabled) DockSearch() else null }
    CompositionLocalProvider(LocalDockSearch provides search, content = content)
}

@Composable
internal fun BindDockSearch(expanded: Boolean, toggle: () -> Unit) {
    val search = LocalDockSearch.current ?: return
    val currentExpanded = rememberUpdatedState(expanded)
    val currentToggle = rememberUpdatedState(toggle)
    DisposableEffect(search) {
        val binding = DockSearch.Binding(currentExpanded, currentToggle)
        search.binding = binding
        onDispose {
            if (search.binding === binding) search.binding = null
        }
    }
}
