package takagi.ru.monica.autofill_ng

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.bitwarden.BitwardenVault
import takagi.ru.monica.repository.PasswordRepository
import java.util.UUID

class AutofillSaveScopeInstrumentedTest : MdbxAutofillFixture() {
    @Test fun persistedDefaultTracksChangesAndCustomRemainsIndependent() = runBlocking {
        val preferences = AutofillPreferences(context)
        val previous = preferences.saveCheckScope.first()
        val default = preferences.v2DefaultScope.first()
        try {
            preferences.setSaveCheckScope(AutofillSaveScope())
            preferences.setV2DefaultScope(AutofillScope.Bitwarden(2))
            assertEquals(setOf(AutofillScope.Bitwarden(2)), preferences.effectiveSaveCheckScopes.first())
            preferences.setV2DefaultScope(AutofillScope.KeePass(3))
            assertEquals(setOf(AutofillScope.KeePass(3)), preferences.effectiveSaveCheckScopes.first())
            val chosen = AutofillSaveScope(false, setOf("bitwarden:1", "mdbx:4", "future:5"))
            preferences.setSaveCheckScope(chosen)
            preferences.setV2DefaultScope(AutofillScope.All)
            assertEquals(chosen, AutofillPreferences(context).saveCheckScope.first())
            assertEquals(setOf(AutofillScope.Bitwarden(1), AutofillScope.Mdbx(4)), preferences.effectiveSaveCheckScopes.first())
            preferences.setSaveCheckScope(chosen.copy(followDefault = true))
            assertEquals(setOf(AutofillScope.All), preferences.effectiveSaveCheckScopes.first())
        } finally {
            preferences.setSaveCheckScope(previous)
            preferences.setV2DefaultScope(default)
        }
    }

    @Test fun selectedBitwardenAndMdbxExcludeOtherVaultsBeforeRead() = runBlocking {
        val bwIds = (1..2).map {
            val key = UUID.randomUUID().toString()
            database.bitwardenVaultDao().insert(BitwardenVault(email = "$key@example.invalid", accountKey = key))
        }
        try {
            val seed = PasswordEntry(title = "Synthetic", username = security.encryptData("native-user"),
                password = "synthetic", website = "https://native.example")
            val localId = database.passwordEntryDao().insertPasswordEntry(seed)
            val selected = database.passwordEntryDao().insertPasswordEntry(seed.copy(bitwardenVaultId = bwIds[0], bitwardenCipherId = "selected"))
            val other = database.passwordEntryDao().insertPasswordEntry(seed.copy(bitwardenVaultId = bwIds[1], bitwardenCipherId = "other"))
            val native = fixture()
            val damaged = fixture().also { it.file.writeText("synthetic damaged unselected file") }
            val scopes = setOf<AutofillScope>(AutofillScope.Bitwarden(bwIds[0]), AutofillScope.Mdbx(native.databaseId))
            val projected = PasswordRepository(database.passwordEntryDao()).getAutofillSaveMatchEntries(scopes)
            assertEquals(listOf(selected), projected.map { it.id })
            val result = scan(scopes)
            assertFalse(result.incomplete)
            assertEquals(2, result.candidates.size)
            assertTrue(result.candidates.any { it.id == selected })
            assertFalse(result.candidates.any { it.id == localId || it.id == other })
            assertEquals(setOf(native.databaseId), result.nativeEntries.values.map { it.mdbxDatabaseId }.toSet())
            assertEquals(2, result.totalSources)
            assertTrue(scan(setOf(AutofillScope.Mdbx(damaged.databaseId))).incomplete)
            assertTrue(scan(setOf(AutofillScope.Mdbx(Long.MAX_VALUE))).incomplete)
            assertTrue(scan(emptySet()).incomplete)
        } finally { bwIds.forEach { database.bitwardenVaultDao().deleteById(it) } }
    }

    private suspend fun scan(scopes: Set<AutofillScope>): AutofillSaveCandidateScan = loadAutofillSaveCandidates(
        database, PasswordRepository(database.passwordEntryDao()), security,
        AutofillPasswordSource(context, security, takagi.ru.monica.security.SecurityManager.dataReadGeneration.value,
            active::get, database, loginCandidatesOnly = true), "native-user", "", "https://native.example",
        "Local", { "Credential $it" }, active::get, scopes = scopes,
    )
}
