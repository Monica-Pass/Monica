package takagi.ru.monica.autofill_ng

import android.os.Bundle
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.repository.PasswordRepository
import uniffi.mdbx_ffi.MdbxWriteCommand
import uniffi.mdbx_ffi.openVault

/** End-to-end candidate scan over real encrypted files, in an explicitly owned synthetic user. */
class AutofillSaveLoadPerformanceTest : MdbxAutofillFixture() {
    @Test fun unrelatedLargeNotesCannotBlockCandidateLoading() = runBlocking {
        val id = database.passwordEntryDao().insertPasswordEntry(PasswordEntry(
            title = "Matching", username = security.encryptData("native-user"), password = "synthetic",
            website = "https://native.example"))
        database.passwordEntryDao().insertPasswordEntry(PasswordEntry(
            title = "Unrelated", username = "other", password = "synthetic",
            notes = "x".repeat(3 * 1024 * 1024), website = "https://unrelated.example"))
        val scan = scan()
        assertFalse("Unrelated notes must not prevent login matching", scan.incomplete)
        assertEquals(listOf(id), scan.candidates.map { it.id })
    }

    @Test fun loginSaveDoesNotReadUnrelatedWalletPayloads() = runBlocking {
        fixture()
        fixture(type = "card", payload = """{"schema":"future-wallet","kind":"bank_card"}""")
        val scan = scan()
        assertFalse("Saving a login does not require interpreting a wallet", scan.incomplete)
        assertEquals(1, scan.candidates.size)
        val fillSource = source()
        fillSource.load(AutofillScope.Mdbx())
        assertTrue("Ordinary wallet autofill must still report the unreadable card",
            fillSource.unavailableMdbxDatabaseIds.isNotEmpty())
    }

    @Test fun projectedRoomMatchesKeepOwnershipAndVisibilitySemantics() = runBlocking {
        val seed = PasswordEntry(title = "Same title", username = security.encryptData("native-user"),
            password = security.encryptData("synthetic-secret"), website = "https://native.example")
        val samples = listOf(seed, seed.copy(bitwardenVaultId = 51, bitwardenCipherId = "synthetic-cipher"),
            seed.copy(keepassDatabaseId = 52, keepassEntryUuid = UUID.randomUUID().toString(), keepassGroupPath = "Group"),
            seed.copy(keepassDatabaseId = 52, bitwardenVaultId = 51),
            seed.copy(keepassDatabaseId = 52, bitwardenVaultId = 51, keepassGroupUuid = "group", bitwardenLocalModified = true),
            seed.copy(keepassDatabaseId = 52, bitwardenVaultId = 51, bitwardenRevisionDate = "revision"),
            seed.copy(isArchived = true), seed.copy(isDeleted = true), seed.copy(loginType = "SSO"),
            seed.copy(loginType = "STEAM_MAFILE"), seed.copy(website = "https://native.example.evil.invalid"),
            seed.copy(website = "https://other.example, https://NATIVE.EXAMPLE./path"),
            seed.copy(username = security.encryptData("different")))
        val expected = mutableListOf<Long>()
        for (entry in samples) {
            val id = database.passwordEntryDao().insertPasswordEntry(entry)
            val account = AutofillSecretResolver.decryptPasswordOrNull(security, entry.username)
            if (AutofillSaveMatchPolicy.matches(entry, account, "native-user", "", "https://native.example")) expected += id
        }
        val before = database.passwordEntryDao().getAllPasswordEntriesSync()
        val result = scan()
        assertFalse(result.incomplete)
        assertEquals(expected, result.candidates.map { it.id })
        assertTrue(result.candidates.filter { it.source.startsWith("Local") }.all { it.source.contains("Credential") })
        assertEquals(before, database.passwordEntryDao().getAllPasswordEntriesSync())
    }

    @Test fun invalidLoginStillMakesLoginScanIncomplete() = runBlocking {
        fixture()
        fixture(payload = """{"schema":"future-login","username":"native-user"}""")
        val result = scan()
        assertTrue(result.incomplete)
        assertEquals(1, result.candidates.size)
    }

    @Test fun roomManyEntries() = runBlocking {
        val encryptedAccount = security.encryptData("native-user")
        val encryptedPassword = security.encryptData("synthetic-scan-password")
        database.passwordEntryDao().commitLocalPasswordSave {
            repeat(3000) { index ->
                database.passwordEntryDao().insertPasswordEntry(PasswordEntry(
                    title = "Synthetic $index", username = encryptedAccount, password = encryptedPassword,
                    notes = "Synthetic notes ".repeat(200),
                    website = if (index % 1000 == 0) "https://native.example" else "https://unrelated.example",
                ))
            }
        }
        repeat(3) { round ->
            val start = SystemClock.elapsedRealtimeNanos()
            val scan = scan()
            val elapsed = (SystemClock.elapsedRealtimeNanos() - start) / 1e6
            assertFalse(scan.incomplete)
            assertEquals(3, scan.candidates.size)
            report("room rows=3000 round=$round scanMs=$elapsed")
        }
    }

    @Test fun nativeManyVaults() = runBlocking {
        repeat(4) { vaultIndex ->
            val fixture = fixture()
            val vault = openVault(fixture.file.path, vaultPassword, "save-scan-fixture")
            try {
                val commands = (1 until 100).map {
                    MdbxWriteCommand.CreateEntry(UUID.randomUUID().toString(), fixture.folderId,
                        "login", "Synthetic login $it", LOGIN)
                } + (0 until 100).map {
                    MdbxWriteCommand.CreateEntry(UUID.randomUUID().toString(), fixture.folderId,
                        "card", "Synthetic card $it", CARD)
                }
                vault.executeWriteOperation(UUID.randomUUID().toString(), "save-scan-fixture", commands)
            } finally { vault.close() }
            if (vaultIndex == 0 || vaultIndex == 3) repeat(3) { round ->
                val start = SystemClock.elapsedRealtimeNanos()
                val scan = scan()
                val elapsed = (SystemClock.elapsedRealtimeNanos() - start) / 1e6
                assertFalse(scan.incomplete)
                assertEquals((vaultIndex + 1) * 100, scan.candidates.size)
                report("native vaults=${vaultIndex + 1} loginsPerVault=100 cardsPerVault=100 round=$round scanMs=$elapsed")
            }
        }
    }

    @Test fun progressiveMatchesKeepEarlierVaultSelectionsValid() = runBlocking {
        val first = fixture()
        fixture()
        val local = database.passwordEntryDao().insertPasswordEntry(PasswordEntry(title = "Local first",
            username = security.encryptData("native-user"), password = "synthetic", website = "https://native.example"))
        val source = AutofillPasswordSource(context, security,
            takagi.ru.monica.security.SecurityManager.dataReadGeneration.value, active::get, database, loginCandidatesOnly = true)
        val updates = mutableListOf<AutofillSaveCandidateScan>()
        val result = loadAutofillSaveCandidates(database, PasswordRepository(database.passwordEntryDao()), security,
            source, "native-user", "", "https://native.example", "Local", { "Credential $it" }, active::get,
            onProgress = { updates += it })
        assertEquals(listOf(local), updates.first().candidates.map { it.id })
        assertTrue(updates.first().loading)
        assertEquals(listOf(1, 2, 3), updates.map { it.checkedSources })
        assertEquals(listOf(1, 2, 3), updates.map { it.candidates.size })
        assertFalse(result.loading)
        val original = result.nativeEntries.values.single { it.mdbxDatabaseId == first.databaseId }
        assertTrue(source.isCurrent(original))
        assertNotNull(source.resolve(original))
        source.clear()
        assertNull(source.resolve(original))
    }

    @Test fun emptyAccountSkipsUnreadableNativeSources() = runBlocking {
        val f = fixture()
        f.file.writeText("synthetic unreadable vault")
        var updates = 0
        val result = loadAutofillSaveCandidates(database, PasswordRepository(database.passwordEntryDao()), security,
            source(), "", "", "https://native.example", "Local", { "Credential $it" }, active::get,
            onProgress = { updates++ })
        assertFalse(result.requiresReview)
        assertEquals(0, updates)
    }

    @Test fun revokedAfterFirstProgressCannotPublishNativeResults() = runBlocking {
        fixture()
        var updates = 0
        try {
            loadAutofillSaveCandidates(database, PasswordRepository(database.passwordEntryDao()), security,
                source(), "native-user", "", "https://native.example", "Local", { "Credential $it" }, active::get,
                onProgress = { updates++; active.set(false) })
            fail("Revoked scan must cancel")
        } catch (_: kotlinx.coroutines.CancellationException) { }
        assertEquals(1, updates)
    }

    private suspend fun scan(): AutofillSaveCandidateScan = loadAutofillSaveCandidates(
        database, PasswordRepository(database.passwordEntryDao()), security, AutofillPasswordSource(context, security,
            takagi.ru.monica.security.SecurityManager.dataReadGeneration.value, active::get, database,
            loginCandidatesOnly = true), "native-user", "",
        "https://native.example", "Local", { "Credential $it" }, active::get,
    )

    private fun report(value: String) = InstrumentationRegistry.getInstrumentation().sendStatus(2, Bundle().apply {
        putString("stream", "SAVE_LOAD332 $value\n")
    })
}
