package takagi.ru.monica.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import takagi.ru.monica.data.PasswordEntry

class PasswordQuickAccessSheetTest {

    @Test
    fun topHandoffConsumesOnlyTheGuardWindowAndThenLetsSheetReceiveDrag() {
        val guard = PasswordQuickAccessTopHandoffGuard(guardPx = 24f)

        assertEquals(8f, guard.consume(8f, listAtTop = true), 0.001f)
        assertEquals(8f, guard.consume(8f, listAtTop = true), 0.001f)
        assertEquals(8f, guard.consume(20f, listAtTop = true), 0.001f)
        assertEquals(24f, guard.consumedPx, 0.001f)
    }

    @Test
    fun leavingTopOrReversingDirectionResetsHandoffWindow() {
        val leavingTopGuard = PasswordQuickAccessTopHandoffGuard(guardPx = 24f)
        leavingTopGuard.consume(12f, listAtTop = true)
        assertEquals(0f, leavingTopGuard.consume(10f, listAtTop = false), 0.001f)
        assertEquals(0f, leavingTopGuard.consumedPx, 0.001f)

        val reversingGuard = PasswordQuickAccessTopHandoffGuard(guardPx = 24f)
        reversingGuard.consume(12f, listAtTop = true)
        assertEquals(0f, reversingGuard.consume(-6f, listAtTop = true), 0.001f)
        assertEquals(0f, reversingGuard.consumedPx, 0.001f)
    }

    @Test
    fun recentItemsDiscardInvalidRecordsAndUseStableTieBreak() {
        val items = listOf(
            item(id = 1L, openCount = 3, lastOpenedAt = 100L),
            item(id = 3L, openCount = 1, lastOpenedAt = 200L),
            item(id = 2L, openCount = 2, lastOpenedAt = 200L),
            item(id = 4L, openCount = 0, lastOpenedAt = 300L),
            item(id = 5L, openCount = 1, lastOpenedAt = 0L)
        )

        assertEquals(
            listOf(3L, 2L, 1L),
            rankRecentPasswordQuickAccessItems(items).map { it.entry.id }
        )
    }

    @Test
    fun frequentItemsRequireRepeatedUseAndSortByCountThenRecency() {
        val items = listOf(
            item(id = 1L, openCount = 1, lastOpenedAt = 500L),
            item(id = 2L, openCount = 4, lastOpenedAt = 100L),
            item(id = 3L, openCount = 2, lastOpenedAt = 300L),
            item(id = 4L, openCount = 4, lastOpenedAt = 200L)
        )

        assertEquals(
            listOf(4L, 2L, 3L),
            rankFrequentPasswordQuickAccessItems(items).map { it.entry.id }
        )
    }

    @Test
    fun rankingLimitIsAppliedAfterFilteringAndSorting() {
        val items = listOf(
            item(id = 1L, openCount = 2, lastOpenedAt = 100L),
            item(id = 2L, openCount = 3, lastOpenedAt = 200L),
            item(id = 3L, openCount = 4, lastOpenedAt = 300L)
        )

        assertEquals(
            listOf(3L, 2L),
            rankFrequentPasswordQuickAccessItems(items, limit = 2).map { it.entry.id }
        )
        assertTrue(rankRecentPasswordQuickAccessItems(items, limit = -1).isEmpty())
    }

    @Test
    fun identityShowsAccountBeforeNormalizedSiteAndOmitsEmptyPlaceholder() {
        val entry = passwordEntry(
            id = 1L,
            username = "alice@example.com",
            website = "https://www.example.com/login"
        )

        assertEquals(
            "alice@example.com • example.com",
            passwordQuickAccessIdentity(entry)
        )
        assertEquals(
            "",
            passwordQuickAccessIdentity(passwordEntry(id = 2L))
        )
        for (title in listOf("example.com", "https://www.example.com/", "EXAMPLE.COM", "https://example.com/login")) {
            assertEquals("alice@example.com", passwordQuickAccessIdentity(entry.copy(title = title)))
        }
        assertEquals("example.com", passwordQuickAccessIdentity(entry.copy(title = entry.username)))
        assertEquals("", passwordQuickAccessIdentity(entry.copy(title = "example.com", username = "")))
        assertEquals("", passwordQuickAccessIdentity(entry.copy(title = "example.com", username = "example.com")))
        assertEquals("example.com", passwordQuickAccessIdentity(entry.copy(title = "Work account", username = "example.com")))
        assertEquals("alice@example.com • example.com", passwordQuickAccessIdentity(entry.copy(title = "Other account")))
        assertEquals("alice@example.com • example.com", passwordQuickAccessIdentity(entry.copy(title = "other.example.com")))
    }

    @Test
    fun nativeKeePassIdsAndSameTitleEntriesRetainIndependentCounts() {
        val nativeId = 0x4000000000000001L
        val rows = listOf(item(1, 2, 100), item(nativeId, 7, 200))
            .map { it.copy(entry = it.entry.copy(title = "Same title")) }
        assertEquals(listOf(nativeId, 1L), rankFrequentPasswordQuickAccessItems(rows).map { it.entry.id })
        assertEquals(listOf(7, 2), rankFrequentPasswordQuickAccessItems(rows).map { it.openCount })
    }

    private fun item(id: Long, openCount: Int, lastOpenedAt: Long): PasswordQuickAccessItem {
        return PasswordQuickAccessItem(
            entry = passwordEntry(id = id),
            openCount = openCount,
            lastOpenedAt = lastOpenedAt
        )
    }

    private fun passwordEntry(
        id: Long,
        username: String = "",
        website: String = ""
    ): PasswordEntry {
        return PasswordEntry(
            id = id,
            title = "Entry $id",
            website = website,
            username = username,
            password = ""
        )
    }

}
