package takagi.ru.monica.data.model

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.security.WalletExpiryRecord
import takagi.ru.monica.security.WalletExpiryInventory

class WalletExpiryTest {
    private val today = LocalDate.of(2028, 2, 29)
    private fun doc(raw: String) = DocumentData(DocumentType.PASSPORT, "synthetic", "", expiryDate = raw)
    @Test fun bankMonthIsInclusiveEvenInLeapYearsAndShortYearsDoNotMoveWithTheClock() {
        assertEquals(today, WalletExpiry.bankCard("2", "28"))
        assertEquals(today, WalletExpiry.bankCard("02", " 2028 "))
        assertEquals(LocalDate.of(2027, 2, 28), WalletExpiry.bankCard("02", "2027"))
        assertEquals(LocalDate.of(2000, 12, 31), WalletExpiry.bankCard("12", "00"))
        for ((month, year) in listOf("" to "28", "13" to "28", "00" to "2028", "2" to "8", "2" to "0000",
            "+2" to "28", "2" to "2x", "2" to "028", "２" to "28")) assertNull(WalletExpiry.bankCard(month, year))
    }
    @Test fun documentDatesAreStrictAndAmbiguousOrPerpetualDatesStayUnclassified() {
        for (text in listOf("2028/02/29", "2028-2-29", "2028.2.29", " 2028年2月29日 ")) assertEquals(today, WalletExpiry.document(doc(text)))
        for (text in listOf("", "长期有效", "永久", "03/04/2028", "2027-02-29", "2028-04-31", "2028/1-2",
            "2028-02", "0000/01/01", "2028-02-29T12:00:00Z")) assertNull(WalletExpiry.document(doc(text)))
    }
    @Test fun onlyTheExplicitExpiryOfTheDocumentCountsIncludingForWalletPasses() {
        val template = doc("").copy(walletTemplate = "REWARDS", issuedDate = "2000/01/01",
            walletFields = mapOf("pointsExpiry" to "2001-01-01", "departure" to "2002/01/01"))
        assertNull(WalletExpiry.document(template))
        assertEquals(today, WalletExpiry.document(template.copy(expiryDate = "2028/2/29")))
    }
    @Test fun todayAndTheThirtiethDayAreStillValidUpcomingDates() {
        assertEquals(WalletExpiryStatus.EXPIRED, WalletExpiry.status(today.minusDays(1), today))
        assertEquals(WalletExpiryStatus.DUE_TODAY, WalletExpiry.status(today, today))
        assertEquals(WalletExpiryStatus.DUE_SOON, WalletExpiry.status(today.plusDays(1), today))
        assertEquals(WalletExpiryStatus.DUE_SOON, WalletExpiry.status(today.plusDays(30), today))
        assertEquals(WalletExpiryStatus.VALID, WalletExpiry.status(today.plusDays(31), today))
    }
    @Test fun reportKeepsDueTodayWithUpcomingAndCountsWithinTheSelectedVault() {
        fun entry(id: Long, days: Long, scope: String = "local") = WalletExpiryRecord(id, ItemType.DOCUMENT, scope, "doc", today.plusDays(days))
        val report = WalletExpiryInventory(listOf(entry(1, 30), entry(2, -1), entry(3, 0), entry(4, 31), entry(5, -2, "keepass_1")),
            setOf("mdbx_2"))
        val all = report.report("all", today)
        assertEquals(listOf(5L, 2L), all.expired.map { it.id }); assertEquals(listOf(3L, 1L), all.upcoming.map { it.id })
        assertTrue(all.incomplete)
        assertEquals(listOf(2L), report.report("local", today).expired.map { it.id })
        assertFalse(report.report("local", today).incomplete)
        assertTrue(report.report("bitwarden_2", today).expired.isEmpty())
    }
    @Test fun analysisDropsSensitiveFieldsAndSkipsDeletedArchivedAndUnreadableDates() {
        val item = SecureItem(id = 7, itemType = ItemType.DOCUMENT, title = "sample", itemData = CardWalletDataCodec.encodeDocumentData(doc("2028/2/29")))
        assertEquals(WalletExpiryRecord(7, ItemType.DOCUMENT, "local", "sample", today), WalletExpiryRecord.read(item,"local") { it })
        assertNull(WalletExpiryRecord.read(item.copy(isDeleted = true),"local") { error("must not decrypt") })
        assertNull(WalletExpiryRecord.read(item.copy(isArchived = true),"local") { error("must not decrypt") })
        assertNull(WalletExpiryRecord.read(item.copy(itemData = "invalid"), "local") { error("unreadable") })
        val perpetual = item.copy(itemData = CardWalletDataCodec.encodeDocumentData(doc("长期有效")))
        assertEquals(WalletExpiryRecord(7, ItemType.DOCUMENT, "local", "", null), WalletExpiryRecord.read(perpetual, "local") { it })
    }
}
