package takagi.ru.monica.credentialexchange

import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.bitwarden.repository.BitwardenRepository
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.model.StorageTarget
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.viewmodel.*

/** Host stops the target process between these two explicitly selected stages. */
class BitwardenPendingCreateProcessTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val master = "Batch328-synthetic-master!"
    private val prefs by lazy { context.getSharedPreferences("locked-create-process-test",0) }
    private suspend fun prepare(): SecurityManager {
        val user = android.os.Process.myUid()/100000
        check(user>0 && InstrumentationRegistry.getArguments().getString("autofillBatchUser")==user.toString())
        check(takagi.ru.monica.security.SecureStorageStartup.prepareForEntry(context) is takagi.ru.monica.security.SecureStartupResult.Ready)
        return SecurityManager(context).also {
            if (!it.isMasterPasswordSet()) check(it.setMasterPassword(master))
            check(it.unlockVaultWithPassword(master))
        }
    }
    @Test fun seedLockedPendingCreate(): Unit = runBlocking {
        check(!prefs.contains("id"))
        val security=prepare();val f=TransferFixture();val bw=BitwardenRepository.getInstance(context)
        val oldAuto=bw.isAutoSyncEnabled;val oldNever=bw.isNeverLockEnabled
        bw.isAutoSyncEnabled=false;bw.isNeverLockEnabled=false
        val id=requireNotNull(f.bitwarden().databaseId);bw.forceLock(id)
        SessionManager.markLocked();check(security.unlockVaultWithPassword(master))
        val model=PasswordViewModel(f.passwords,security,context=context,strings=takagi.ru.monica.utils.AppLocaleStringResolver(context))
        val editor=model.beginNativePasswordEditor { true }
        try {
            val done=CompletableDeferred<List<SavedPasswordCredential>>()
            withContext(Dispatchers.Main) {
                model.saveCredentialsAcrossTargets(PasswordEntry(title=f.prefix,username="",password="",website=""),
                    listOf(PasswordCredentialDraft(username="synthetic",password="retained-pending-secret")),
                    listOf(StorageTarget.Bitwarden(id,null))) { done.complete(it) }
            }
            val row=withTimeout(10_000){done.await()}.single().firstPasswordId
            assertFalse(SessionManager.isUnlocked.value);assertFalse(bw.isVaultUnlocked(id))
            assertEquals(0,f.server.requestCount)
            check(prefs.edit().putLong("id",row).putLong("vault",id).putInt("pid",android.os.Process.myPid())
                .putBoolean("auto",oldAuto).putBoolean("never",oldNever).commit())
        } finally {
            editor.close();model.viewModelScope.cancel();f.model.viewModelScope.cancel()
            takagi.ru.monica.bitwarden.sync.BitwardenMutationSyncBridge.unregister(f)
            f.server.shutdown()
        }
    }
    @Test fun coldProcessRetainsPendingCreateAndLock(): Unit = runBlocking {
        assertNotEquals(prefs.getInt("pid",-1),android.os.Process.myPid())
        val id=prefs.getLong("id",-1);val vault=prefs.getLong("vault",-1);check(id>0&&vault>0)
        assertFalse(SessionManager.isUnlocked.value)
        val security=prepare();val db=PasswordDatabase.getDatabase(context);val bw=BitwardenRepository.getInstance(context)
        assertFalse(SessionManager.isUnlocked.value);assertFalse(bw.isVaultUnlocked(vault))
        assertTrue(requireNotNull(db.bitwardenVaultDao().getVaultById(vault)).isLocked)
        val row=requireNotNull(db.passwordEntryDao().getPasswordEntryById(id))
        assertEquals("retained-pending-secret",security.decryptData(row.password))
        assertTrue(row.password.startsWith("MDK|"));assertNull(row.bitwardenCipherId)
        assertEquals(listOf(id),db.passwordEntryDao().getLocalEntriesPendingUpload(vault).map{it.id})
        security.markVaultAuthenticated()
        assertTrue(bw.unlock(vault,"Synthetic transfer fixture password") is BitwardenRepository.UnlockResult.Success)
        assertEquals(row,db.passwordEntryDao().getPasswordEntryById(id))
        bw.forceLock(vault);db.passwordEntryDao().deletePasswordEntryById(id);db.bitwardenVaultDao().deleteById(vault)
        bw.isAutoSyncEnabled=prefs.getBoolean("auto",true);bw.isNeverLockEnabled=prefs.getBoolean("never",false)
        prefs.edit().clear().commit()
    }
}
