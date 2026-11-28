package takagi.ru.monica.credentialexchange

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.data.*
import takagi.ru.monica.repository.*
import uniffi.mdbx_ffi.*
import java.util.UUID

class MdbxImportNativeIntegrationTest {
    private suspend fun <T> native(f: TransferFixture, id: Long, block: (MdbxVault) -> T): T {
        val path = requireNotNull(f.db.localMdbxDatabaseDao().getDatabaseById(id)).filePath
        return openVault(path, "Synthetic transfer fixture password", "import-independent-peer").use(block)
    }

    @Test fun stagedTypesCommitTogetherAndRepeatedFinishDoesNotOverwritePeer() = runBlocking {
        val f = TransferFixture()
        try {
            val target = f.mdbx()
            val writer = ImportDestinationWriter(f.context, target, f.passwords, f.secureItems)
            writer.validate()
            val before = native(f, target.databaseId) { it.diagnosticsSummary().commitCount }
            val passwordId = writer.insertPassword(PasswordEntry(title=f.prefix, username="synthetic", website="",
                password=f.security.encryptData("original"), mdbxNativeRef="foreign source reference"))
            val noteId = writer.insertSecureItem(SecureItem(itemType=ItemType.NOTE, title=f.prefix,
                itemData="{\"content\":\"original note\"}", mdbxNativeRef="foreign source reference"))
            writer.insertPasskey(PasskeyEntry(credentialId=f.credentialId, rpId=f.rpId, rpName=f.prefix,
                userId=f.userHandle, userName="synthetic", userDisplayName="Synthetic",
                publicKey=android.util.Base64.encodeToString(f.pair.public.encoded,android.util.Base64.NO_WRAP),
                privateKeyAlias=android.util.Base64.encodeToString(f.pair.private.encoded,android.util.Base64.NO_WRAP),
                mdbxNativeRef="foreign source reference"))
            assertEquals(before,native(f,target.databaseId) { it.diagnosticsSummary().commitCount })
            assertNull(f.db.passwordEntryDao().getPasswordEntryById(passwordId)!!.mdbxNativeRef)
            assertNull(f.db.secureItemDao().getItemById(noteId)!!.mdbxNativeRef)
            writer.finish()
            assertEquals(0,writer.uncommittedPasswordCount+writer.uncommittedSecureItemCount+writer.uncommittedPasskeyCount)
            assertEquals(0,writer.supplementalFailures)
            native(f,target.databaseId) { vault ->
                assertEquals(before+1uL,vault.diagnosticsSummary().commitCount)
                val objects=readMdbxNativeBrowser(vault).objects.values
                assertEquals(setOf("login","note","passkey"),objects.map { it.type }.toSet())
                val password=objects.single { it.type=="login" }
                vault.executeWriteOperation(UUID.randomUUID().toString(),"peer-after-import",listOf(
                    MdbxWriteCommand.UpdateEntry(password.id,password.collectionId,"login","peer title",
                        "{\"password_plain\":\"peer\",\"future\":900719925474099312345}")))
            }
            val count=native(f,target.databaseId) { it.diagnosticsSummary().commitCount }
            writer.finish()
            native(f,target.databaseId) { vault ->
                assertEquals(count,vault.diagnosticsSummary().commitCount)
                val password=readMdbxNativeBrowser(vault).objects.values.single { it.type=="login" }
                assertEquals("peer title",password.title)
                assertTrue(readMdbxNativeObject(vault,password.id).payload.contains("900719925474099312345"))
            }
        } finally { f.close() }
    }

    @Test fun failedBatchRetainsIntentAndRetryUsesOriginalIdentity() = runBlocking {
        val f=TransferFixture()
        try {
            val target=f.mdbx()
            val writer=ImportDestinationWriter(f.context,target,f.passwords,f.secureItems)
            writer.validate()
            val id=writer.insertPassword(PasswordEntry(title=f.prefix,username="synthetic",website="",
                password=f.security.encryptData("original")))
            val staged=requireNotNull(f.db.passwordEntryDao().getPasswordEntryById(id))
            val source=requireNotNull(f.db.localMdbxDatabaseDao().getDatabaseById(target.databaseId))
            val before=native(f,target.databaseId) { it.diagnosticsSummary().commitCount }
            f.db.localMdbxDatabaseDao().updateDatabase(source.copy(filePath=source.filePath+".missing"))
            try { writer.finish() } finally { f.db.localMdbxDatabaseDao().updateDatabase(source) }
            assertEquals(1,writer.uncommittedPasswordCount)
            assertEquals(staged,f.db.passwordEntryDao().getPasswordEntryById(id))
            writer.finish()
            assertEquals(0,writer.uncommittedPasswordCount)
            native(f,target.databaseId) { vault ->
                assertEquals(before+1uL,vault.diagnosticsSummary().commitCount)
                assertEquals(1,readMdbxNativeBrowser(vault).objects.size)
                assertNotNull(vault.getObjectSummary(mdbx2PhysicalEntryId(vault.info().vaultId,mdbxPasswordObjectId(staged))))
            }
        } finally { f.close() }
    }
}
