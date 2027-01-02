package takagi.ru.monica.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import takagi.ru.monica.data.AuthenticatorSortMode
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.data.model.TotpData
import takagi.ru.monica.ui.totp.sortTotpItems
import java.util.Date

class TotpSortTest {

    private fun item(id: Long, title: String, createdAt: Long, favorite: Boolean = false) = SecureItem(
        id = id,
        itemType = ItemType.TOTP,
        title = title,
        isFavorite = favorite,
        createdAt = Date(createdAt),
        itemData = "{}"
    )

    private val items = listOf(
        item(1, "GitHub", createdAt = 300),
        item(2, "apple", createdAt = 100),
        item(3, "GitHub", createdAt = 200)
    )
    private val data = mapOf(
        1L to TotpData(secret = "s", issuer = "GitHub", accountName = "zoe@example.com"),
        2L to TotpData(secret = "s", issuer = "Apple", accountName = "amy@example.com"),
        3L to TotpData(secret = "s", issuer = "github", accountName = "amy@example.com")
    )

    @Test
    fun manualKeepsSavedOrder() {
        assertEquals(listOf(1L, 2L, 3L), sortTotpItems(items, data, AuthenticatorSortMode.MANUAL).map { it.id })
    }

    @Test
    fun nameSortsByIssuerThenAccount() {
        assertEquals(listOf(2L, 3L, 1L), sortTotpItems(items, data, AuthenticatorSortMode.NAME).map { it.id })
    }

    @Test
    fun newestAndOldestSortByCreationTime() {
        assertEquals(listOf(1L, 3L, 2L), sortTotpItems(items, data, AuthenticatorSortMode.NEWEST).map { it.id })
        assertEquals(listOf(2L, 3L, 1L), sortTotpItems(items, data, AuthenticatorSortMode.OLDEST).map { it.id })
    }

    @Test
    fun favoritesStayFirstAndMissingDataFallsBackToTitle() {
        val withFavorite = items + item(4, "Zulu", createdAt = 50, favorite = true)
        assertEquals(
            listOf(4L, 2L, 3L, 1L),
            sortTotpItems(withFavorite, data, AuthenticatorSortMode.NAME).map { it.id }
        )
    }

    @Test
    fun unknownStoredValueFallsBackToManual() {
        assertEquals(AuthenticatorSortMode.MANUAL, AuthenticatorSortMode.fromStoredValue("bogus"))
        assertEquals(AuthenticatorSortMode.NAME, AuthenticatorSortMode.fromStoredValue(" name "))
    }
}
