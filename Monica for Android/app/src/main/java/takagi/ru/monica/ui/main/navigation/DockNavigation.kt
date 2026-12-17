package takagi.ru.monica.ui.main.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import takagi.ru.monica.data.AppSettings
import takagi.ru.monica.data.BottomNavContentTab
import takagi.ru.monica.data.DockEntry
import takagi.ru.monica.data.DockLayout
import takagi.ru.monica.data.dockLayout

internal class DockNavigation(
    val layout: DockLayout,
    val tabs: List<BottomNavItem>,
    val current: BottomNavItem,
    val selected: BottomNavItem,
    val hidden: Boolean,
    val select: (BottomNavItem) -> Unit,
) {
    val shortcuts = current.contentTab?.let { layout.slots(DockEntry.valueOf(it.name)) }.orEmpty()
    fun openShortcut(entry: DockEntry) = select(entry.tab.toBottomNavItem())
}

@Composable
internal fun rememberDockNavigation(appSettings: AppSettings, initialTab: Int): DockNavigation {
    val bottomNavVisibility = appSettings.bottomNavVisibility

    val dockLayout = remember(appSettings.bottomNavOrder, bottomNavVisibility, appSettings.dockShortcuts, appSettings.autoHideBottomNavWhenSingleTab) {
        appSettings.dockLayout()
    }
    val dataTabItems = dockLayout.dock.map { it.tab.toBottomNavItem() }
    val shouldHideBottomNavigation = dockLayout.autoHide && dataTabItems.size == 1

    val tabs = buildList {
        addAll(dataTabItems)
        if (!shouldHideBottomNavigation) {
            add(BottomNavItem.Settings)
        }
    }

    val defaultTabKey = remember(initialTab, tabs) {
        if (initialTab == 0 && tabs.isNotEmpty()) {
            tabs.first().key
        } else {
            indexToDefaultTabKey(initialTab)
        }
    }
    var selectedTabKey by rememberSaveable { mutableStateOf(defaultTabKey) }
    var startupAutoTabApplied by rememberSaveable { mutableStateOf(false) }
    val hasCustomBottomNavConfig = remember(appSettings.bottomNavOrder, bottomNavVisibility) {
        appSettings.bottomNavOrder != BottomNavContentTab.DEFAULT_ORDER ||
            bottomNavVisibility != takagi.ru.monica.data.BottomNavVisibility()
    }

    val selectedPage = DockEntry.pages.find { it.name == selectedTabKey }
    val owner = selectedPage?.let(dockLayout::owner)
    LaunchedEffect(tabs, selectedTabKey, owner) {
        if (owner == null && tabs.none { it.key == selectedTabKey }) selectedTabKey = tabs.first().key
    }
    LaunchedEffect(initialTab, tabs, hasCustomBottomNavConfig, startupAutoTabApplied) {
        if (
            initialTab == 0 &&
            !startupAutoTabApplied &&
            hasCustomBottomNavConfig &&
            tabs.isNotEmpty()
        ) {
            selectedTabKey = tabs.first().key
            startupAutoTabApplied = true
        }
    }

    val currentTab = if (owner != null && selectedPage != null) {
        selectedPage.tab.toBottomNavItem()
    } else {
        tabs.firstOrNull { it.key == selectedTabKey } ?: tabs.first()
    }
    val selectedDockTab = owner?.tab?.toBottomNavItem() ?: currentTab

    BackHandler(enabled = owner != null) {
        selectedTabKey = selectedDockTab.key
    }

    return remember(dockLayout, tabs, currentTab, selectedDockTab, shouldHideBottomNavigation) {
        DockNavigation(dockLayout, tabs, currentTab, selectedDockTab, shouldHideBottomNavigation) {
            selectedTabKey = it.key
        }
    }
}
