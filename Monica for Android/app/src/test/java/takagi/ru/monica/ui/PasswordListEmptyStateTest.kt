package takagi.ru.monica.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.viewmodel.CategoryFilter

class PasswordListEmptyStateTest {
    private fun message(filter: CategoryFilter, query: String = "", extra: Boolean = false, folders: Boolean = false) =
        resolvePasswordListEmptyStateMessage(filter, query, extra,
            quickFoldersEnabledForCurrentFilter = folders, hasQuickFolderShortcuts = folders)

    @Test fun filtersAndSearchOverrideEmptyListPrompts() {
        val filtered = PasswordListEmptyStateMessage(R.string.no_results)
        assertEquals(filtered, message(CategoryFilter.All, extra = true))
        assertEquals(filtered, message(CategoryFilter.Custom(42L), "  "))
        assertEquals(filtered, message(CategoryFilter.Archived, extra = true))
        assertEquals(filtered, message(CategoryFilter.Local, extra = true, folders = true))
        assertEquals(PasswordListEmptyStateMessage(R.string.no_results, R.string.passkey_no_search_results_hint),
            message(CategoryFilter.Custom(42L), "missing", extra = true))
    }

    @Test fun clearingFiltersRestoresTheCorrectEmptyScope() {
        assertEquals(R.string.no_passwords_saved, message(CategoryFilter.All, "  ").titleRes)
        assertEquals(R.string.archive_empty_hint, message(CategoryFilter.Archived).titleRes)
        assertEquals(R.string.password_list_quick_folder_root_empty_hint,
            message(CategoryFilter.Local, folders = true).subtitleRes)
    }
}
