package takagi.ru.monica.repository

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.SecurityAnalysisScopeOption
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.security.WalletExpiryInventory
import takagi.ru.monica.security.WalletExpiryRecord

/** Analyze the same standalone items as the wallet, keeping only titles, dates and navigation IDs. */
internal class WalletExpirySource(
    private val repository: SecureItemRepository,
    private val decrypt: (String) -> String,
    private val readNative: suspend (Long, List<SecureItem>) -> WalletExpiryInventory,
) {
    fun observe(openKeePass: Set<Long>, openBitwarden: Set<Long>, authorized: () -> Boolean) = combine(
        repository.getItemsByType(ItemType.BANK_CARD), repository.getItemsByType(ItemType.DOCUMENT),
    ) { cards, documents ->
        val records = mutableListOf<WalletExpiryRecord>()
        val incomplete = mutableSetOf<String>()
        val native = mutableMapOf<Long, MutableList<SecureItem>>()
        for (item in cards + documents) {
            currentCoroutineContext().ensureActive()
            if (!authorized()) return@combine WalletExpiryInventory()
            if (item.isDeleted || item.isArchived) continue
            val kp = item.keepassDatabaseId
            val bw = item.bitwardenVaultId
            val mx = item.mdbxDatabaseId
            if (listOfNotNull(kp, bw, mx).size > 1) continue
            val scope = when {
                mx != null -> { native.getOrPut(mx) { mutableListOf() }.add(item); continue }
                kp != null && kp in openKeePass -> "keepass_$kp"
                bw != null && bw in openBitwarden -> "bitwarden_$bw"
                kp == null && bw == null && item.bitwardenCipherId.isNullOrBlank() -> SecurityAnalysisScopeOption.KEY_LOCAL
                else -> continue
            }
            val record = WalletExpiryRecord.read(item, scope, decrypt)
            if (record == null) incomplete += scope else records += record
        }
        for ((id, rows) in native) {
            if (!authorized()) return@combine WalletExpiryInventory()
            try {
                val result = readNative(id, rows)
                records += result.records
                incomplete += result.incompleteScopes
            } catch (cancelled: CancellationException) { throw cancelled }
              catch (_: Exception) { incomplete += "mdbx_$id" }
        }
        if (authorized()) WalletExpiryInventory(records, incomplete) else WalletExpiryInventory()
    }.flowOn(Dispatchers.IO)
}
