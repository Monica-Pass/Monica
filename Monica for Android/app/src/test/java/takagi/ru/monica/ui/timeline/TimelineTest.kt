package takagi.ru.monica.ui.timeline

import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineTest {
    private val day = LocalDate.of(2026, 12, 23)
    private val event = TimelineEvent("1", day, "09:30", "1", "Monica", "local", "Personal",
        "Notes", EventKind.NOTE, 1L, noteId = 1L)

    @Test fun sameTitleInOtherVaultDoesNotMatch() {
        val filter = TimelineFilters(query = "NIC", vault = "local")
        assertTrue(filter.matches(event))
        assertFalse(filter.matches(event.copy(vault = "bitwarden_1")))
        assertFalse(filter.matches(event.copy(title = "Other")))
    }

    @Test fun notesIncludeRestoredNotesButNotOtherEditsOrTrashRestores() {
        val filter = TimelineFilters(kind = EventKind.NOTE)
        assertTrue(filter.matches(event))
        assertTrue(filter.matches(event.copy(kind = EventKind.RESTORE)))
        assertFalse(filter.matches(event.copy(kind = EventKind.EDIT, noteId = null)))
        assertFalse(filter.matches(event.copy(kind = EventKind.RESTORE, noteId = null)))
    }

    @Test fun exactMinuteAndOvernightBoundsAreInclusive() {
        val exact = TimelinePeriod(day, start = LocalTime.of(9, 30))
        assertTrue(exact.contains(event))
        assertFalse(exact.contains(event.copy(time = "09:31")))
        val range = exact.copy(to = day.plusDays(1), end = LocalTime.of(1, 5))
        assertTrue(range.valid)
        assertFalse(range.copy(to = day).valid)
        assertFalse(range.contains(event.copy(time = "09:29")))
        assertTrue(range.contains(event))
        assertTrue(range.contains(event.copy(day = range.to, time = "01:05")))
        assertFalse(range.contains(event.copy(day = range.to, time = "01:06")))
        assertFalse(range.contains(event.copy(day = day.minusDays(1))))
    }
}
