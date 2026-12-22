package takagi.ru.monica.steam

import android.net.Uri
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.security.SecureStartupResult
import takagi.ru.monica.security.SecureStorageStartup
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.steam.data.*
import takagi.ru.monica.steam.ui.SteamViewModel
import takagi.ru.monica.steam.ui.readSteamStorageSource
import takagi.ru.monica.steam.ui.saveSteamStorageSource

class SteamMultiImportTest {
    @Test fun importTwoTokensAndRejectConflictingReimportsWithoutChangingEitherRow() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(SecureStorageStartup.prepareForEntry(context, 15000) is SecureStartupResult.Ready)
        val oldSource = readSteamStorageSource(context)
        val db = Room.inMemoryDatabaseBuilder(context, SteamDatabase::class.java).build()
        val repo = SteamAccountRepository(db.steamAccountDao(), SecurityManager(context))
        val file = File(context.cacheDir, "synthetic-${UUID.randomUUID()}.maFile")
        var model: SteamViewModel? = null
        try {
            saveSteamStorageSource(context, SteamStorageSource.Local)
            val vm = withContext(Dispatchers.Main) { SteamViewModel(context, repo) }.also { model = it }
            val a = "76561198000000001"
            val b = "76561198000000002"
            val firstKey = "MTIzNDU2Nzg5MDEyMzQ1Njc4OTA="
            val secondKey = "YWJjZGVmZ2hpamtsbW5vcHFyc3Q="
            suspend fun importToken(id: String, key: String, top: String = "76561197960265728", session: Boolean = true) {
                val token = if (session) ""","AccessToken":"fixture-$id","RefreshToken":"refresh-$id"""" else ""
                file.writeText("""{"steamid":$top,"Session":{"SteamID":$id$token},"shared_secret":"$key","account_name":"same"}""")
                withContext(Dispatchers.Main) { vm.importMaFile(Uri.fromFile(file), null, "", "", "") }
                withTimeout(10000) { vm.uiState.first { !it.loading } }
            }
            importToken(a, firstKey)
            importToken(b, secondKey)
            withTimeout(10000) { vm.uiState.first { it.accounts.size == 2 } }
            val reloaded = SteamAccountRepository(db.steamAccountDao(), SecurityManager(context))
            val saved = reloaded.getAccounts()
            assertEquals(listOf(a,b), saved.map { it.steamId })
            assertTrue(saved[0].sharedSecret == firstKey && saved[1].sharedSecret == secondKey)
            assertTrue(saved.all { it.accessToken == "fixture-${it.steamId}" })
            val rows = db.steamAccountDao().getAccounts()
            assertTrue(rows.none { it.steamId == a || it.steamId == b })
            importToken(b, secondKey, top = a)
            assertEquals(context.getString(R.string.steam_import_conflict), vm.uiState.value.message)
            importToken(a, secondKey)
            importToken(a, firstKey, session = false)
            assertTrue(rows == db.steamAccountDao().getAccounts())
            val next = saved.first().copy(accessToken = "new-session", refreshToken = "rotated")
            assertTrue(reloaded.persistRefresh(saved.first(), next))
            assertFalse(reloaded.persistRefresh(saved.first(), saved.first().copy(accessToken = "late")))
            assertTrue(reloaded.getAccounts().first().refreshToken == "rotated")
            assertTrue(reloaded.getAccounts().last() == saved.last())
        } finally {
            model?.viewModelScope?.coroutineContext?.get(Job)?.cancelAndJoin()
            db.close()
            file.delete()
            saveSteamStorageSource(context, oldSource)
        }
    }
}
