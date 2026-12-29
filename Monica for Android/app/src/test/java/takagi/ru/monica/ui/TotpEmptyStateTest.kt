package takagi.ru.monica.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class TotpEmptyStateTest {
    @Test
    fun searchWinsEvenInsideCategory() {
        assertEquals(TotpEmptyState.Search, resolveTotpEmptyState("bank", true))
        assertEquals(TotpEmptyState.Search, resolveTotpEmptyState("bank", false))
    }

    @Test
    fun blankQueryHonorsCurrentScope() {
        assertEquals(TotpEmptyState.Filtered, resolveTotpEmptyState("  ", true))
        assertEquals(TotpEmptyState.Empty, resolveTotpEmptyState("", false))
        assertEquals(TotpEmptyState.Empty, resolveTotpEmptyState("  ", false))
    }
}
