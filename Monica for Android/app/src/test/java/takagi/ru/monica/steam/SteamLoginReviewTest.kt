package takagi.ru.monica.steam

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.steam.data.SteamAccount
import takagi.ru.monica.steam.network.SteamPendingLogin
import takagi.ru.monica.steam.network.loadPendingLoginDetails
import takagi.ru.monica.steam.ui.SteamAccountLogins
import takagi.ru.monica.steam.ui.SteamUiState
import takagi.ru.monica.steam.ui.loginsFor

class SteamLoginReviewTest {
    private val login = SteamPendingLogin(33, 1, "", "", "", "Synthetic device")

    @Test fun nonDefaultDetailHasItsOwnRequestsAndCannotBorrowAnotherIdentity() {
        val first = SteamAccount(1, "76561198000000001", "first", "", "", "fixture", null, null, null,
            "fixture", null, null, "", true, 0, 1, 1)
        val second = first.copy(id = 2, steamId = "76561198000000002", selected = false)
        val state = SteamUiState(accounts = listOf(first, second), selectedAccountId = first.id,
            pendingLogins = listOf(SteamAccountLogins(second.id, second.steamId, listOf(login))))
        assertEquals(listOf(login), state.loginsFor(second)?.requests)
        assertNull(state.loginsFor(first))
        assertNull(state.loginsFor(second.copy(steamId = first.steamId)))
        assertNull(state.loginsFor(second.copy(accessToken = null)))
    }

    @Test fun failedDetailsAreNotAnEmptyAccount() {
        val error = IOException()
        assertSame(error, runCatching { loadPendingLoginDetails(listOf(33L)) { throw error } }.exceptionOrNull())
        assertTrue(loadPendingLoginDetails(emptyList()) { error("unexpected load") }.isEmpty())
    }

    @Test fun oneUnavailableRequestDoesNotHideAnother() {
        assertEquals(listOf(login), loadPendingLoginDetails(listOf(32L, 33L, 33L)) {
            if (it == 32L) throw IOException()
            login
        })
    }
}
