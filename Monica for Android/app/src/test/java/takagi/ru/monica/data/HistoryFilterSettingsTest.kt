package takagi.ru.monica.data

import org.junit.Assert.*
import org.junit.Test

class HistoryFilterSettingsTest {
    private val types = listOf("SYMBOL", "PASSWORD", "PASSPHRASE", "PIN", "AUTOFILL")
    @Test fun autofillShortcutExcludesOtherGeneratorsAndUnknownOrigins() {
        val selected = HistoryFilterSettings.only("AUTOFILL")
        assertEquals(listOf("AUTOFILL"), (types + "FUTURE").filter(selected::shouldShow))
        assertFalse(selected.isAll)
    }
    @Test fun eachShortcutSelectsExactlyOneCategory() {
        types.forEach { type -> assertEquals(listOf(type), types.filter(HistoryFilterSettings.only(type)::shouldShow)) }
    }
    @Test fun allRestoresLegacyEmptyAndMixedSelectionsIncludingUnknownRecords() {
        val mixed = HistoryFilterSettings(showSymbol = false, showPassword = false, showPassphrase = false)
        assertEquals(listOf("PIN", "AUTOFILL"), types.filter(mixed::shouldShow))
        assertFalse(mixed.isAll)
        assertTrue(types.none(HistoryFilterSettings.only("")::shouldShow))
        val reset = HistoryFilterSettings()
        assertTrue(reset.isAll)
        assertEquals(types + "FUTURE", (types + "FUTURE").filter(reset::shouldShow))
    }
}
