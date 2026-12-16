package takagi.ru.monica.autofill_ng

import android.content.Intent
import android.util.Base64
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.bitwarden.repository.BitwardenRepository
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.bitwarden.BitwardenVault
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.utils.SettingsManager

/** Host runs seed, stops the process, then runs save in a different PID. Owned test user only. */
class BitwardenAutofillColdProcessTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val db by lazy { PasswordDatabase.getDatabase(context) }
    private val security by lazy { SecurityManager(context) }
    private val prefs by lazy { context.getSharedPreferences("autofill-cold-save-fixture", 0) }
    private val master = "Batch328-synthetic-master!"
    private val title = "Synthetic cold Bitwarden login"

    @Test fun seed(): Unit = runBlocking {
        val user = android.os.Process.myUid() / 100000
        check(user > 0 && InstrumentationRegistry.getArguments().getString("autofillBatchUser") == user.toString())
        check(takagi.ru.monica.security.SecureStorageStartup.prepareForEntry(context) is
            takagi.ru.monica.security.SecureStartupResult.Ready)
        check(!prefs.contains("vault"))
        if (!security.isMasterPasswordSet()) check(security.setMasterPassword(master))
        check(security.unlockVaultWithPassword(master))
        val settings = SettingsManager(context)
        settings.updateBiometricEnabled(false)
        settings.updateAutofillKeepUnlocked(false)
        settings.updateAutoLockMinutes(5)
        val bw = BitwardenRepository.getInstance(context)
        prefs.edit().putBoolean("never", bw.isNeverLockEnabled).putBoolean("sync", bw.isAutoSyncEnabled).commit()
        bw.isNeverLockEnabled = true
        bw.isAutoSyncEnabled = false
        fun stored(value: String) = Base64.encodeToString(value.toByteArray(), Base64.NO_WRAP)
        fun key(value: Int) = stored(Base64.encodeToString(ByteArray(32) { value.toByte() }, Base64.NO_WRAP))
        val uuid = java.util.UUID.randomUUID().toString()
        val vault = db.bitwardenVaultDao().insert(BitwardenVault(email = "cold-$uuid@example.invalid",
            canonicalEmail = "cold-$uuid@example.invalid", userId = uuid, accountKey = "cold-$uuid",
            serverUrl = "https://autofill.example.invalid", apiUrl = "https://autofill.example.invalid",
            identityUrl = "https://autofill.example.invalid", encryptedEncKey = key(3), encryptedMacKey = key(5),
            encryptedAccessToken = stored("synthetic-token"), isLocked = false, isConnected = true,
            syncEnabled = false, displayName = "Synthetic cold account"))
        val row = db.passwordEntryDao().insertPasswordEntry(PasswordEntry(title = title,
            username = security.encryptData("cold-synthetic-user"), password = security.encryptData("cold-old-password"),
            website = "https://cold-save.example.invalid", bitwardenVaultId = vault))
        prefs.edit().putLong("vault", vault).putLong("row", row).putInt("pid", android.os.Process.myPid()).commit()
        SessionManager.markLocked()
    }

    @Test fun saveAfterProcessRestart(): Unit = runBlocking {
        assertNotEquals(prefs.getInt("pid", -1), android.os.Process.myPid())
        val id = prefs.getLong("row", -1)
        val vault = prefs.getLong("vault", -1)
        assertTrue(id > 0 && vault > 0)
        assertFalse(SessionManager.isUnlocked.value)
        assertFalse(BitwardenRepository.getInstance(context).isVaultUnlocked(vault))
        val strings = AppLocaleStringResolver(context)
        val intent = Intent(context, AutofillSaveTransparentActivity::class.java).apply {
            putExtra(AutofillSaveTransparentActivity.EXTRA_USERNAME, "cold-synthetic-user")
            putExtra(AutofillSaveTransparentActivity.EXTRA_PASSWORD, "cold-new-password")
            putExtra(AutofillSaveTransparentActivity.EXTRA_WEBSITE, "https://cold-save.example.invalid")
        }
        ActivityScenario.launch<AutofillSaveTransparentActivity>(intent).use { scenario ->
            compose.waitUntil(15_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size == 1 }
            compose.onNode(hasSetTextAction()).performTextReplacement(master)
            scenario.onActivity { WindowCompat.getInsetsController(it.window, it.window.decorView).hide(WindowInsetsCompat.Type.ime()) }
            compose.onNodeWithText(strings.get(R.string.confirm)).performClick()
            compose.waitUntil(15_000) { compose.onAllNodesWithText(title).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText(title).performClick()
            val save = hasTestTag("password_editor_save") and isEnabled()
            compose.waitUntil("Editor must finish loading before saving", 15_000) {
                compose.onAllNodes(save).fetchSemanticsNodes().size == 1
            }
            compose.onNode(save).assertIsDisplayed().performClick()
            compose.waitUntil(15_000) { runBlocking { db.passwordEntryDao().getPasswordEntryById(id)?.let {
                security.decryptData(it.password) == "cold-new-password"
            } == true } }
        }
        val row = requireNotNull(db.passwordEntryDao().getPasswordEntryById(id))
        assertEquals(vault, row.bitwardenVaultId)
        assertTrue(row.bitwardenLocalModified)
        assertEquals("cold-old-password", security.decryptData(db.passwordHistoryDao().getHistoryByEntryIdSync(id).single().password))
        assertFalse(SessionManager.isUnlocked.value)
        val bw = BitwardenRepository.getInstance(context)
        assertFalse(bw.isVaultUnlocked(vault))
        db.passwordEntryDao().deletePasswordEntryById(id)
        db.bitwardenVaultDao().deleteById(vault)
        bw.isNeverLockEnabled = prefs.getBoolean("never", false)
        bw.isAutoSyncEnabled = prefs.getBoolean("sync", true)
        prefs.edit().clear().commit()
    }
}
