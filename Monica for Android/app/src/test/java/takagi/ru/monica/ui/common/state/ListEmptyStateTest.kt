package takagi.ru.monica.ui.common.state

import org.junit.Assert.assertEquals
import org.junit.Test

class ListEmptyStateTest {
    @Test
    fun searchWinsEvenInsideCategory() {
        assertEquals(ListEmptyState.Search, resolveListEmptyState("bank", true))
        assertEquals(ListEmptyState.Search, resolveListEmptyState("bank", false))
    }

    @Test
    fun blankQueryHonorsCurrentScope() {
        assertEquals(ListEmptyState.Filtered, resolveListEmptyState("  ", true))
        assertEquals(ListEmptyState.Empty, resolveListEmptyState("", false))
        assertEquals(ListEmptyState.Empty, resolveListEmptyState("  ", false))
    }
}
