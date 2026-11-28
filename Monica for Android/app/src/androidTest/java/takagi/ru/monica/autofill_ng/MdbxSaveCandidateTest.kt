package takagi.ru.monica.autofill_ng

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.repository.Mdbx2NativeReadSessions
import takagi.ru.monica.repository.MdbxPasswordEditor
import uniffi.mdbx_ffi.openVault

class MdbxSaveCandidateTest : MdbxAutofillFixture() {
    override val useAppDatabaseForNativeWriters = true

    @Test fun originalWithoutRoomCandidateUpdatesSameNativeObject() = runBlocking {
        Mdbx2NativeReadSessions.updateForeground(true)
        val f=fixture(); val source=source(); val row=source.load(AutofillScope.Mdbx(f.databaseId)).single()
        assertTrue(row.id < 0)
        assertTrue(database.passwordEntryDao().getAllByMdbxDatabaseIdSync(f.databaseId).isEmpty())
        val id=checkNotNull(source.materializeMdbxSaveCandidate(row))
        assertTrue(id > 0)
        val projected=database.passwordEntryDao().getPasswordEntryById(id)!!
        assertEquals(f.objectId,projected.replicaGroupId)
        val editor=MdbxPasswordEditor(context,database,security); val lease=editor.begin(active::get)
        try {
            val loaded=editor.load(projected)
            val saved=editor.save(f.databaseId,listOf(loaded.copy(password="synthetic-new-recommended") to emptyList())).single()
            assertEquals(id,saved.id)
        } finally { lease.close() }
        val peer=openVault(f.file.path,vaultPassword,"save-candidate-independent")
        try {
            assertEquals(1,peer.listObjectSummaries(f.folderId,null,20u,null).items.size)
            assertTrue(peer.getObject(f.folderId,f.objectId)!!.payloadJson.contains("synthetic-new-recommended"))
        } finally { peer.close() }
    }

    @Test fun externallyChangedOrRevokedCandidateNeverMaterializesStaleSelection() = runBlocking {
        Mdbx2NativeReadSessions.updateForeground(true)
        val f=fixture(); val source=source(); val row=source.load(AutofillScope.Mdbx(f.databaseId)).single()
        replace(f,payload=LOGIN.replace("native-secret","external-new"))
        assertNull(source.materializeMdbxSaveCandidate(row))
        assertTrue(database.passwordEntryDao().getAllByMdbxDatabaseIdSync(f.databaseId).isEmpty())
        val fresh=source.load(AutofillScope.Mdbx(f.databaseId)).single()
        active.set(false)
        assertNull(source.materializeMdbxSaveCandidate(fresh))
        assertTrue(database.passwordEntryDao().getAllByMdbxDatabaseIdSync(f.databaseId).isEmpty())
    }
}
