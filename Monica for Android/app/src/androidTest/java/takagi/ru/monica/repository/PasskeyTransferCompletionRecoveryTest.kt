package takagi.ru.monica.repository

import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.credentialexchange.*
import takagi.ru.monica.data.*
import takagi.ru.monica.security.*
import takagi.ru.monica.viewmodel.PasskeyViewModel

class PasskeyTransferCompletionRecoveryTest {
    private suspend fun scenario(nativeSource: Boolean) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(android.os.Process.myUid() / 100000 > 0)
        check(InstrumentationRegistry.getArguments().getString("autofillIsolatedUser") == "true")
        val security = SecurityManager(context)
        val password = "Batch328-synthetic-master!"
        if (!security.isMasterPasswordSet()) check(security.setMasterPassword(password))
        check(security.unlockVaultWithPassword(password))
        SessionManager.markUnlocked(); Mdbx2NativeReadSessions.updateForeground(true)
        val f = TransferFixture()
        val model = PasskeyViewModel(f.passkeys, strings = takagi.ru.monica.utils.StringResolver { _, _ -> "Synthetic failure" })
        try {
            f.passkeys.savePasskey(TargetedImportCoordinator.exchangeContent(f.decoded()).passkeys.single()
                .copy(id = 0, boundPasswordId = null, backupEligible = true, backupState = false))
            val local = f.importedKeys(ImportDestination.Local).single()
            val source = if (nativeSource) f.passkeys.transferToMdbx(local.id, f.mdbx().databaseId) else local
            val target = f.mdbx()
            val stage = if (nativeSource) "source-native-committed" else "source-room-committed"
            val interrupted = runCatching { PasskeyMdbxTransfer(context).transfer(source.id, target.databaseId, null, false) {
                if (it == stage) error("Synthetic interruption after source deletion")
            } }
            assertEquals("Synthetic interruption after source deletion", interrupted.exceptionOrNull()?.message)
            if (nativeSource) assertTrue(f.mdbx.nativeBrowser(source.mdbxDatabaseId!!).objects.isEmpty())
            else assertNull(f.db.passkeyDao().getPasskeyByRecordId(source.id))
            val targetBefore = f.mdbx.nativeBrowser(target.databaseId)
            assertEquals(1, targetBefore.objects.size)
            Mdbx2NativeReadSessions.clear()
            val result = model.transferPasskey(source.copy(mdbxDatabaseId = target.databaseId, mdbxFolderId = null), false)
            assertTrue("Outer ViewModel retry must recover after source deletion: ${result.exceptionOrNull()}", result.isSuccess)
            assertEquals(targetBefore.objects, f.mdbx.nativeBrowser(target.databaseId).objects)
            assertNull(f.db.passkeyDao().getPasskeyByRecordId(source.id))
            assertEquals(targetBefore.objects.keys.single(), MdbxNativeReference.decode(result.getOrThrow().mdbxNativeRef)!!.objectId)
        } finally { model.viewModelScope.cancel(); f.close() }
    }

    @Test fun localMoveRetriesAfterRoomSourceDeletion() = runBlocking { scenario(false) }
    @Test fun nativeMoveRetriesAfterSourceTombstone() = runBlocking { scenario(true) }
}
