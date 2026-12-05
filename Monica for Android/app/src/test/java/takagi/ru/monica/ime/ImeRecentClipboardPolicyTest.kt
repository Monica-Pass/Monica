package takagi.ru.monica.ime

import org.junit.Assert.*
import org.junit.Test

class ImeRecentClipboardPolicyTest {
    @Test fun freshnessRejectsMissingFutureAndExpiredTimestamps() {
        assertEquals(120_000L, ImeRecentClipboardPolicy.remainingMillis(500_000, 500_000))
        assertEquals(1L, ImeRecentClipboardPolicy.remainingMillis(500_000, 619_999))
        listOf(0L, -1L, 620_001L, 500_000L).forEach {
            assertEquals(0L, ImeRecentClipboardPolicy.remainingMillis(it, 620_000))
        }
    }

    @Test fun sensitiveTextIsAbsentFromSuggestionIncludingItsToken() {
        val suggestion = requireNotNull(ImeRecentClipboardPolicy.suggestion("private-example", 10, 11, true))
        assertNull(suggestion.preview)
        assertFalse(suggestion.toString().contains("private-example"))
    }

    @Test fun sameTextCopiedAgainAndReplacementHaveDifferentIdentities() {
        fun token(text: String, time: Long) = ImeRecentClipboardPolicy.suggestion(text, time, 100, false)!!.token
        assertEquals(token("A", 10), token("A", 10))
        assertNotEquals(token("A", 10), token("A", 11))
        assertNotEquals(token("A", 10), token("B", 10))
    }

    @Test fun previewIsBoundedAndSingleLineWithoutChangingTheIdentity() {
        val text = "A\nB\tC\rD\u0000" + "x".repeat(500)
        val preview = ImeRecentClipboardPolicy.suggestion(text, 10, 11, false)!!
        assertEquals(160, preview.preview!!.length)
        assertTrue(preview.preview.startsWith("A B C D "))
        assertEquals(preview.token, ImeRecentClipboardPolicy.suggestion(text, 10, 11, true)!!.token)
    }

    @Test fun emptyOversizedAndOldTextDoNotCreateSuggestions() {
        assertNull(ImeRecentClipboardPolicy.suggestion("", 10, 11, false))
        assertNull(ImeRecentClipboardPolicy.suggestion("x".repeat(100_001), 10, 11, false))
        assertNull(ImeRecentClipboardPolicy.suggestion("old", 10, 120_010, false))
    }
}
