package takagi.ru.monica.security

import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.data.SecurityAnalysisScopeOption
import takagi.ru.monica.data.model.CardWalletDataCodec
import takagi.ru.monica.data.model.WalletExpiry
import takagi.ru.monica.data.model.WalletExpiryStatus
import java.time.LocalDate

/** Only these fields may outlive decoding a wallet row. No PAN, CVV, document number or payload. */
internal data class WalletExpiryRecord(
    val id: Long, val type: ItemType, val scopeKey: String, val title: String, val date: LocalDate?,
) {
    companion object {
        fun read(item: SecureItem, scopeKey: String, decrypt: (String) -> String): WalletExpiryRecord? {
            if (item.isArchived || item.isDeleted) return null
            val date = when (item.itemType) {
                ItemType.BANK_CARD -> {
                    val card = CardWalletDataCodec.parseBankCardData(item.itemData, decrypt) ?: return null
                    WalletExpiry.bankCard(card.expiryMonth, card.expiryYear)
                }
                ItemType.DOCUMENT -> {
                    val document = CardWalletDataCodec.parseDocumentData(item.itemData, decrypt) ?: return null
                    WalletExpiry.document(document)
                }
                else -> return null
            }
            return WalletExpiryRecord(item.id, item.itemType, scopeKey, if (date == null) "" else item.title, date)
        }
    }
}

internal data class WalletExpiryInventory(
    val records: List<WalletExpiryRecord> = emptyList(),
    val incompleteScopes: Set<String> = emptySet(),
) {
    val scopeCounts = records.groupingBy { it.scopeKey }.eachCount()

    fun report(scope: String, today: LocalDate): WalletExpiryReport {
        val all = scope == SecurityAnalysisScopeOption.KEY_ALL
        val due = records.asSequence().filter { (all || it.scopeKey == scope) && it.date != null }
            .filter { WalletExpiry.status(it.date!!, today) != WalletExpiryStatus.VALID }
            .sortedWith(compareBy<WalletExpiryRecord> { it.date }.thenBy { it.title }.thenBy { it.id })
            .toList()
        val (expired, upcoming) = due.partition { it.date!! < today }
        return WalletExpiryReport(expired, upcoming, if (all) incompleteScopes.isNotEmpty() else scope in incompleteScopes)
    }
}

internal data class WalletExpiryReport(
    val expired: List<WalletExpiryRecord>, val upcoming: List<WalletExpiryRecord>, val incomplete: Boolean,
)
