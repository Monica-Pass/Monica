package takagi.ru.monica.bitwarden

import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.BackupPreferences
import takagi.ru.monica.repository.PasswordRepository
import takagi.ru.monica.repository.SecureItemRepository
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.utils.*
import java.io.File

/** Host runs each phase in a new process, installing the fixed APK over the baseline. */
class BitwardenUpgradeBackupTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val password = "Synthetic-PR198-upgrade!"
    private val backupPassword = "Synthetic-PR198-backup!"
    private fun authorize() {
        check(context.packageName in setOf(
            "takagi.ru.monica.autofilllandscapemain334.scrollfix",
            "takagi.ru.monica.prf335main.localedebug",
            "takagi.ru.monica.prf335fd.localedebug",
        ))
        check(InstrumentationRegistry.getArguments().getString("isolatedPackage") == context.packageName)
    }
    private fun key() = BitwardenCrypto.SymmetricCryptoKey(ByteArray(32) { it.toByte() }, ByteArray(32) { (it + 32).toByte() })
    private suspend fun verifyRecords() {
        val security = SecurityManager(context)
        assertTrue(security.unlockVaultWithPassword(password)); SessionManager.markUnlocked()
        val row = PasswordDatabase.getDatabase(context).passwordEntryDao().getAllPasswordEntriesSync()
            .single { it.title == "PR198 retained record" }
        assertEquals("synthetic-account", row.username)
        assertEquals("Synthetic persisted 密码", security.decryptData(row.password))
        val key = key()
        try { assertEquals("Bitwarden persisted 中文", BitwardenCrypto.decryptToString(File(context.filesDir, "pr198-cipher").readText(), key)) }
        finally { key.clear() }
    }

    @Test fun seedBeforeUpgrade(): Unit = runBlocking {
        authorize()
        val security = SecurityManager(context)
        check(!security.isMasterPasswordSet())
        check(!File(context.filesDir, "pr198-cipher").exists())
        check(security.setMasterPassword(password)); assertTrue(security.unlockVaultWithPassword(password))
        SessionManager.markUnlocked()
        val db = PasswordDatabase.getDatabase(context)
        check(db.passwordEntryDao().getAllPasswordEntriesSync().isEmpty())
        db.passwordEntryDao().insertPasswordEntry(PasswordEntry(title = "PR198 retained record", website = "https://example.invalid",
            username = "synthetic-account", password = security.encryptData("Synthetic persisted 密码")))
        val key = key()
        try { File(context.filesDir, "pr198-cipher").writeText(BitwardenCrypto.encryptString("Bitwarden persisted 中文", key)) }
        finally { key.clear() }
        val (archive, report) = WebDavHelper(context).createBackupZip(db.passwordEntryDao().getAllPasswordEntriesSync(),
            emptyList(), BackupPreferences(), backupEncryptionPassword = backupPassword).getOrThrow()
        assertTrue(report.success && report.dataComplete)
        assertTrue(report.failedItems.isEmpty() && report.skippedItems.isEmpty())
        archive.copyTo(File(context.filesDir, "pr198-backup.enc.zip"))
        verifyRecords()
    }

    @Test fun verifyAfterUpgradeAndRestoreOldBackup(): Unit = runBlocking {
        authorize(); verifyRecords()
        val helper = WebDavHelper(context); val archive = File(context.filesDir, "pr198-backup.enc.zip")
        assertTrue(helper.restoreFromBackupFile(archive, "wrong", restoreMonicaConfig = false, importDataOnly = true).isFailure)
        val restored = helper.restoreFromBackupFile(archive, backupPassword, overwrite = true,
            restoreMonicaConfig = false, importDataOnly = false).getOrThrow()
        assertTrue(restored.report.failedItems.isEmpty())
        val db = PasswordDatabase.getDatabase(context)
        val result = BackupRestoreApplier.applyRestoreResult(context, restored,
            PasswordRepository(db.passwordEntryDao(), passwordHistoryDao = db.passwordHistoryDao()),
            SecureItemRepository(db.secureItemDao()), true, "SyntheticPr198Upgrade")
        assertEquals(0, result.passwordFailed + result.secureItemFailed + result.passkeyFailed + result.steamAccountFailed)
        verifyRecords()
        db.passwordEntryDao().insertPasswordEntry(PasswordEntry(title = "PR198 new record", website = "https://example.invalid", username = "synthetic-new",
            password = SecurityManager(context).encryptData("New persisted password")))
    }

    @Test fun verifyNewWriteAfterColdRestart(): Unit = runBlocking {
        authorize(); verifyRecords()
        val row = PasswordDatabase.getDatabase(context).passwordEntryDao().getAllPasswordEntriesSync()
            .single { it.title == "PR198 new record" }
        assertEquals("New persisted password", SecurityManager(context).decryptData(row.password))
        val key = key()
        try {
            val cipher = BitwardenCrypto.encryptString("protected", key)
            assertThrows(IllegalArgumentException::class.java) {
                BitwardenCrypto.decryptToString("0." + cipher.substringAfter('.').substringBeforeLast('|'), key)
            }
        } finally { key.clear() }
    }
}
