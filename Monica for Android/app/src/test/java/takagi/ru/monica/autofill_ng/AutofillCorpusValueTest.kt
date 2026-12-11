package takagi.ru.monica.autofill_ng

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutofillCorpusValueTest {
    @Test fun passwordMustFitInFullIncludingUtf16Pairs() {
        val ids = listOf("account", "pass")
        val values = mapOf("account" to "alice", "pass" to "abcd\uD83D\uDD10")
        fun attempt(limit: Int) = AutofillTextRule.prepare(ids, listOf("username", "password"),
            AutofillTextRule.pack(listOf(AutofillTextRule(), AutofillTextRule(limit))), values)
        assertTrue(attempt(5).isEmpty())
        assertTrue(attempt(0).isEmpty())
        assertEquals(values, attempt(6))
        assertEquals(values, attempt(-1))
    }

    @Test fun focusedPartCanArriveFirstButAllPartsUseOneCompleteValue() {
        val ids = listOf(3, 0, 2, 1)
        val hints = ids.map { "cc-number" }
        val rules = AutofillTextRule.pack(ids.map { AutofillTextRule(4, it) })
        fun fill(values: Map<Int,String>) = AutofillTextRule.prepare(ids, hints, rules, values)
        val card = ids.associateWith { "1234 5678-9012 3456" }
        assertEquals(mapOf(0 to "1234", 1 to "5678", 2 to "9012", 3 to "3456"), fill(card))
        assertTrue(fill(card - 1).isEmpty())
        assertTrue(fill(card + (3 to "0000 0000 0000 0000")).isEmpty())
        assertTrue(fill(ids.associateWith { "123456789012345" }).isEmpty())
    }

    @Test fun sixDigitCodeKeepsLeadingZeroAndRejectsDifferentLengths() {
        val ids = (0..5).reversed().toList()
        val hints = ids.map { "one-time-code" }
        val rules = AutofillTextRule.pack(ids.map { AutofillTextRule(1,it) })
        fun fill(code: String) = AutofillTextRule.prepare(ids, hints, rules, ids.associateWith { code })
        assertEquals("012345", fill("012345").toSortedMap().values.joinToString(""))
        assertTrue(fill("12345678").isEmpty())
        assertTrue(fill("1x3456").isEmpty())
    }
}
