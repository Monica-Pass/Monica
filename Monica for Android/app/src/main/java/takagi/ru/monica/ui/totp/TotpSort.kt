package takagi.ru.monica.ui.totp

import takagi.ru.monica.data.AuthenticatorSortMode
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.data.model.TotpData
import java.util.Locale

/**
 * Orders authenticator entries for display without touching the saved manual
 * ranks, so switching back to [AuthenticatorSortMode.MANUAL] restores the
 * drag order exactly. Favorites stay first, matching the existing display
 * order; name order then falls back to account name for equal issuers.
 */
internal fun sortTotpItems(
    items: List<SecureItem>,
    totpDataById: Map<Long, TotpData>,
    mode: AuthenticatorSortMode
): List<SecureItem> {
    if (mode == AuthenticatorSortMode.MANUAL) return items
    val comparator = compareByDescending<SecureItem> { it.isFavorite }.then(
        when (mode) {
            AuthenticatorSortMode.NAME -> compareBy<SecureItem>(
                { nameKey(it, totpDataById[it.id]) },
                { accountKey(totpDataById[it.id]) },
                { it.title.lowercase(Locale.ROOT) },
                { it.id }
            )
            AuthenticatorSortMode.NEWEST -> compareByDescending<SecureItem> { it.createdAt.time }
                .thenBy { it.id }
            AuthenticatorSortMode.OLDEST -> compareBy<SecureItem> { it.createdAt.time }
                .thenBy { it.id }
            AuthenticatorSortMode.MANUAL -> compareBy { it.id }
        }
    )
    return items.sortedWith(comparator)
}

private fun nameKey(item: SecureItem, data: TotpData?): String =
    data?.issuer?.trim()?.takeIf { it.isNotEmpty() }?.lowercase(Locale.ROOT)
        ?: item.title.trim().lowercase(Locale.ROOT)

private fun accountKey(data: TotpData?): String =
    data?.accountName?.trim()?.lowercase(Locale.ROOT).orEmpty()
