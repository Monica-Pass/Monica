package takagi.ru.monica.credentialexchange

import android.net.Uri
import java.io.File
import kotlinx.coroutines.runBlocking
import takagi.ru.monica.autofill_ng.AutofillPasswordSource
import takagi.ru.monica.autofill_ng.AutofillScope
import takagi.ru.monica.data.MdbxTigaMode
import takagi.ru.monica.security.SecurityManager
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

    private fun bitwardenCsv(f: TransferFixture): Uri {
        val file = File(f.root, "bitwarden.csv")
        file.writeText("folder,favorite,type,name,notes,fields,reprompt,login_uri,login_username,login_password,login_totp\n" +
            ",0,login,${f.prefix},,,0,${f.website},fixture-user,fixture-secret,")
        return Uri.fromFile(file)
    }

    @Test fun bitwardenLoginReopensInDetailAndAutofill() = runBlocking {
        val f = TransferFixture()
        try {
            for (mode in listOf(MdbxTigaMode.SKY, MdbxTigaMode.MULTI)) {
                val target = f.mdbx(mode)
                val id = target.databaseId
                assertEquals(1, f.model.importBitwardenCsv(bitwardenCsv(f), target).getOrThrow())
                Mdbx2NativeReadSessions.invalidate(id)
                val row = f.db.passwordEntryDao().getAllByMdbxDatabaseIdSync(id).single()
                val detail = f.mdbx.readPasswordDetail(row)
                assertEquals("fixture-user", detail.entry.username)
                assertEquals("fixture-secret", f.security.decryptData(detail.entry.password))
                val source = AutofillPasswordSource(f.context, f.security, SecurityManager.dataReadGeneration.value, { true }, f.db)
                try {
                    val candidate = source.load(AutofillScope.Mdbx(id)).single()
                    assertEquals("fixture-secret", source.resolve(candidate)?.password)
                } finally { source.clear() }
            }
        } finally { f.close() }
    }

    @Test fun csvKeepsLiteralCipherPrefixAndDeduplicatesWithinBatch() = runBlocking {
        val f = TransferFixture()
        try {
            val target = f.mdbx(MdbxTigaMode.MULTI)
            val file = File(f.root, "prefix.csv")
            val row = ",0,login,${f.prefix},,,0,${f.website},fixture-user,MDK|literal-password,"
            file.writeText("folder,favorite,type,name,notes,fields,reprompt,login_uri,login_username,login_password,login_totp\n$row\n$row")
            assertEquals(1, f.model.importBitwardenCsv(Uri.fromFile(file), target).getOrThrow())
            Mdbx2NativeReadSessions.invalidate(target.databaseId)
            val saved = f.db.passwordEntryDao().getAllByMdbxDatabaseIdSync(target.databaseId).single()
            assertEquals("MDK|literal-password", f.security.decryptData(saved.password))
            assertEquals("MDK|literal-password", f.security.decryptData(f.mdbx.readPasswordDetail(saved).entry.password))
        } finally { f.close() }
    }

    @Test fun duplicateResolvesToPersistedIdBeforeAndAfterProjectionRebuild() = runBlocking {
        val f = TransferFixture()
        try {
            val target = f.mdbx()
            val draft = PasswordEntry(title = f.prefix, username = "synthetic", website = f.website,
                password = f.security.encryptData("synthetic-secret"))
            val snapshot = takagi.ru.monica.utils.ImportedPasswordSnapshot(
                draft.title, draft.username, draft.website, "synthetic-secret")
            val writer = ImportDestinationWriter(f.context, target, f.passwords, f.secureItems)
            writer.validate(includesPasswords = true)
            val id = writer.insertPassword(draft)
            assertEquals(id, writer.findPassword(snapshot)?.id)
            assertNull(writer.findPassword(snapshot, isDeleted = true))
            writer.finish()
            val dao = f.db.passwordEntryDao()
            dao.deletePasswordEntryById(id)
            val retry = ImportDestinationWriter(f.context, target, f.passwords, f.secureItems)
            retry.validate(includesPasswords = true)
            val restored = requireNotNull(retry.findPassword(snapshot))
            assertTrue(restored.id > 0)
            assertEquals(restored.id, retry.findPassword(snapshot)?.id)
            assertEquals(restored.id, dao.getAllByMdbxDatabaseIdSync(target.databaseId).single().id)
        } finally { f.close() }
    }

    @Test fun powerRejectsUnreadableLoginBeforeStagingOrNativeCommit() = runBlocking {
        val f = TransferFixture()
        try {
            val target = f.mdbx(MdbxTigaMode.POWER)
            val id = target.databaseId
            val failure = f.model.importBitwardenCsv(bitwardenCsv(f), target).exceptionOrNull()
            assertTrue(failure?.cause is MdbxDisclosureDeniedException)
            assertTrue(f.db.passwordEntryDao().getAllByMdbxDatabaseIdSync(id).isEmpty())
            assertTrue(native(f, id) { readMdbxNativeBrowser(it).objects.isEmpty() })
            assertTrue(MdbxImportResumeStore(f.context).list(id).isEmpty())
        } finally { f.close() }
    }

    @Test fun uuidImportUsesHeldSessionAndPreservesCustomFieldOrder() = runBlocking {
        val f = TransferFixture()
        try {
            val target = f.mdbx()
            val objectId = UUID.randomUUID().toString()
            val draft = PasswordEntry(title = f.prefix, username = "fixture-user", website = f.website,
                password = f.security.encryptData("fixture-secret"), mdbxDatabaseId = target.databaseId,
                replicaGroupId = objectId)
            val id = f.db.passwordEntryDao().insertPasswordEntry(draft)
            for (name in listOf("First", "Second")) {
                f.db.customFieldDao().insert(CustomField(entryId = id, title = name, value = "synthetic", sortOrder = 0))
            }
            kotlinx.coroutines.withTimeout(15000) {
                f.mdbx.upsertImportBatch(target.databaseId, listOf(draft.copy(id = id)), emptyList(), emptyList()) {
                    assertEquals(setOf(objectId), it)
                }
            }
            val opened = f.mdbx.readPasswordDetail(draft.copy(id = id))
            assertEquals(listOf("First", "Second"), opened.fields.map { it.title })
        } finally { f.close() }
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
