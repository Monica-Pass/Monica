package takagi.ru.monica.ui.password

import takagi.ru.monica.ui.components.UnifiedCategoryFilterSelection
import takagi.ru.monica.viewmodel.CategoryFilter

/** Manual nearby sync belongs to Monica local, not mixed or external database views. */
internal fun UnifiedCategoryFilterSelection.showsNearbySyncMenu(): Boolean = when (this) {
    UnifiedCategoryFilterSelection.Local,
    UnifiedCategoryFilterSelection.LocalStarred,
    UnifiedCategoryFilterSelection.LocalUncategorized,
    is UnifiedCategoryFilterSelection.Custom -> true
    else -> false
}

internal fun CategoryFilter.showsNearbySyncMenu(): Boolean = when (this) {
    CategoryFilter.Local,
    CategoryFilter.LocalOnly,
    CategoryFilter.LocalStarred,
    CategoryFilter.LocalUncategorized,
    is CategoryFilter.Custom -> true
    else -> false
}
