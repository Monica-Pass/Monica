package takagi.ru.monica.repository

import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.autofill_ng.MdbxAutofillFixture
import takagi.ru.monica.data.*
import takagi.ru.monica.security.SessionManager
import uniffi.mdbx_ffi.*
import uniffi.mdbx_ffi.MdbxTigaMode
import java.util.UUID

class MdbxPasswordDetailReaderTest : MdbxAutofillFixture() {
    override val useAppDatabaseForNativeWriters = true
    private fun unlock() { SessionManager.markUnlocked(); Mdbx2NativeReadSessions.updateForeground(true) }
    @After fun release() { Mdbx2NativeReadSessions.updateForeground(false); SessionManager.markLocked() }
    private suspend fun identity(f: Fixture): PasswordEntry {
        val entry = PasswordEntry(title = "Stale", username = "stale", password = "", website = "",
            mdbxDatabaseId = f.databaseId, replicaGroupId = f.objectId)
        return entry.copy(id = database.passwordEntryDao().insertPasswordEntry(entry))
    }
    private fun <T> native(f: Fixture, block: (MdbxVault) -> T): T {
        val vault = openVault(f.file.path, vaultPassword, "detail-independent-fixture")
        return try { block(vault) } finally { vault.close() }
    }
    private fun emit(value: String) = InstrumentationRegistry.getInstrumentation().sendStatus(0,
        android.os.Bundle().apply { putString("stream", "MDBX_DETAIL_FIXED $value\n") })

    @Test fun selectedReadIsConstantThroughTenThousandUnrelatedObjects() = runBlocking {
        unlock()
        val payload = LOGIN.dropLast(1) + ",\"password_group_id\":\"old-single\",\"future\":{\"n\":900719925474099312345},\"custom_fields\":[{\"title\":\"native field\",\"value\":\"synthetic-value\",\"is_protected\":true}]}"
        val f = fixture(payload = payload, mode = uniffi.mdbx_ffi.MdbxTigaMode.MULTI)
        val row = identity(f)
        val originalPayload = native(f) { readMdbxNativeObject(it, f.objectId).payload }
        var reads = 0
        val reader = MdbxPasswordDetailReader(context, database, security) { vault, id -> reads++; readMdbxNativeObject(vault, id) }
        var previous = 0
        for (size in listOf(0, 100, 500, 5000, 10000)) {
            if (size > previous) native(f) { vault -> (previous until size).chunked(100).forEach { batch ->
                vault.executeWriteOperation(UUID.randomUUID().toString(), "synthetic-scale", batch.map { i ->
                    MdbxWriteCommand.CreateEntry(UUID.randomUUID().toString(), f.folderId, "login", "Unrelated $i", LOGIN)
                })
            } }
            val elapsed = mutableListOf<Double>()
            repeat(4) { sample ->
                reads = 0
                val start = SystemClock.elapsedRealtimeNanos()
                val snapshot = reader.load(row)
                val ms = (SystemClock.elapsedRealtimeNanos() - start) / 1_000_000.0
                if (sample > 0) elapsed += ms // Separate the cold/changed-file sample from warm reads.
                assertEquals(1, reads)
                assertEquals("native-user", snapshot.entry.username)
                assertEquals("native-secret", security.decryptData(snapshot.entry.password))
                assertEquals("synthetic-value", snapshot.fields.single().value)
                assertTrue(snapshot.fields.single().isProtected)
                assertEquals(row, database.passwordEntryDao().getPasswordEntryById(row.id))
                assertTrue(database.customFieldDao().getFieldsByEntryIdSync(row.id).isEmpty())
            }
            emit("unrelated=$size selectedReads=1 warmMs=${elapsed.joinToString(",")}")
            previous = size
        }
        assertEquals(originalPayload, native(f) { readMdbxNativeObject(it, f.objectId).payload })
    }

    @Test fun revocationDuringReadAndAfterReadRejectsLateSnapshot() = runBlocking {
        unlock(); val f = fixture(); val row = identity(f)
        val late = MdbxPasswordDetailReader(context, database, security) { vault, id ->
            readMdbxNativeObject(vault, id).also { Mdbx2NativeReadSessions.updateForeground(false) }
        }
        assertTrue(runCatching { late.load(row) }.isFailure)
        unlock()
        val snapshot = MdbxPasswordDetailReader(context, database, security).load(row)
        SessionManager.markLocked(); SessionManager.markUnlocked()
        assertTrue(runCatching { snapshot.requireCurrent() }.isFailure)
        assertEquals(row, database.passwordEntryDao().getPasswordEntryById(row.id))
    }

    @Test fun pendingExternalPublicationDoesNotBlockSelectedRead() = runBlocking {
        unlock(); val f = fixture(); val row = identity(f)
        val source = database.localMdbxDatabaseDao().getDatabaseById(f.databaseId)!!
        val pending = source.copy(sourceType = MdbxSourceType.LOCAL_EXTERNAL.name,
            workingCopyPath = f.file.path, externalTreeUri = "content://synthetic.unavailable/tree/fixture",
            lastSyncStatus = MdbxSyncStatus.LOCAL_ONLY.name)
        database.localMdbxDatabaseDao().updateDatabase(pending)
        assertEquals("native-user", MdbxPasswordDetailReader(context, database, security).load(row).entry.username)
        assertEquals(pending, database.localMdbxDatabaseDao().getDatabaseById(f.databaseId))
        assertEquals(row, database.passwordEntryDao().getPasswordEntryById(row.id))
    }

    @Test fun sourceReplacementAndUnknownTypeDoNotReuseSelectedSnapshot() = runBlocking {
        unlock(); val first = fixture(); val second = fixture()
        val row = identity(first); val reader = MdbxPasswordDetailReader(context, database, security)
        val read = reader.load(row)
        val source = database.localMdbxDatabaseDao().getDatabaseById(first.databaseId)!!
        database.localMdbxDatabaseDao().updateDatabase(source.copy(filePath = second.file.path))
        assertTrue(runCatching { reader.load(read.entry) }.isFailure)
        database.localMdbxDatabaseDao().updateDatabase(source)
        val future = fixture(type = "com.example.future", payload = "{\"future\":true}")
        val futureRow = identity(future)
        assertTrue(runCatching { reader.load(futureRow) }.isFailure)
        assertEquals("com.example.future", native(future) { it.getObjectSummary(future.objectId)!!.objectTypeId })
        assertEquals(row, database.passwordEntryDao().getPasswordEntryById(row.id))
    }

    @Test fun completeIndexAvoidsUnrelatedDisclosureAndInvalidatesAfterExternalCommit() = runBlocking {
        unlock()
        val payload = LOGIN.dropLast(1) + ",\"password_group_id\":\"synthetic-group\"}"
        val f = fixture(payload = payload, mode = uniffi.mdbx_ffi.MdbxTigaMode.MULTI)
        val row = identity(f)
        native(f) { vault -> vault.executeWriteOperation(UUID.randomUUID().toString(), "unrelated", (0 until 100).map {
            MdbxWriteCommand.CreateEntry(UUID.randomUUID().toString(), f.folderId, "login", "Unrelated", LOGIN)
        }) }
        var reads = 0
        val editor = MdbxPasswordEditor(context, database, security) { vault, id -> reads++; readMdbxNativeObject(vault, id) }
        editor.begin().use {
            editor.load(row); assertEquals("Only the selected login needs full detail and attachments", 1, reads)
            reads = 0; editor.load(row); assertEquals(1, reads)
            val other = UUID.randomUUID().toString()
            native(f) { it.executeWriteOperation(UUID.randomUUID().toString(), "new-group-member", listOf(
                MdbxWriteCommand.CreateEntry(other, f.folderId, "login", "Added remotely", payload))) }
            reads = 0; editor.load(row)
            assertEquals("Both group members need full details after a peer edit", 2, reads)
            assertEquals(2, editor.entries().size)
            reads = 0; editor.load(row); assertEquals(2, reads)
        }
    }

    @Test fun staleGroupHintsNeverAuthorizeAnotherAccountOrCompleteAPartialIndex() = runBlocking {
        unlock()
        val payload = LOGIN.dropLast(1) + ",\"password_group_id\":\"same-group\"}"
        val f = fixture(payload = payload, mode = MdbxTigaMode.MULTI)
        val row = identity(f)
        val sibling = UUID.randomUUID().toString()
        val unrelated = UUID.randomUUID().toString()
        native(f) { vault ->
            vault.executeWriteOperation(UUID.randomUUID().toString(), "seed", buildList {
                add(MdbxWriteCommand.CreateEntry(sibling, f.folderId, "login", "Sibling", payload))
                add(MdbxWriteCommand.CreateEntry(unrelated, f.folderId, "login", "Unrelated", LOGIN))
                repeat(40) { add(MdbxWriteCommand.CreateEntry(UUID.randomUUID().toString(), f.folderId, "login", "Other", LOGIN)) }
            })
        }
        val dao = database.passwordEntryDao()
        dao.insertPasswordEntry(row.copy(id = 0, replicaGroupId = unrelated, passwordGroupId = "same-group"))
        val otherId = dao.insertPasswordEntry(row.copy(id = 0, replicaGroupId = sibling, passwordGroupId = "same-group"))
        val reader = MdbxPasswordDetailReader(context, database, security)
        val selected = reader.load(row)
        val source = database.localMdbxDatabaseDao().getDatabaseById(f.databaseId)!!
        val revision = native(f) { it.getVaultRevision() }
        var previews = 0
        val group = reader.group(selected) { partial ->
            previews++
            assertEquals(listOf(row.id, otherId), partial.map { it.entry.id })
            assertNull(MdbxPasswordGroupIndex.members(source, revision, "same-group"))
        }
        assertEquals(1, previews)
        assertTrue(group.complete)
        assertEquals(listOf(row.id, otherId), group.members.map { it.entry.id })
        assertTrue(reader.group(selected) { fail("Warm group must skip the preview") }.complete)
    }

    @Test fun missingGroupProjectionIsExplicitAndReadDoesNotInsertIt() = runBlocking {
        unlock()
        val payload = LOGIN.dropLast(1) + ",\"password_group_id\":\"missing-member\"}"
        val f = fixture(payload = payload, mode = uniffi.mdbx_ffi.MdbxTigaMode.MULTI); val row = identity(f)
        native(f) { it.executeWriteOperation(UUID.randomUUID().toString(), "other-member", listOf(
            MdbxWriteCommand.CreateEntry(UUID.randomUUID().toString(), f.folderId, "login", "No projection", payload))) }
        val reader = MdbxPasswordDetailReader(context, database, security)
        val selected = reader.load(row); val group = reader.group(selected)
        assertFalse(group.complete); assertEquals(listOf(selected), group.members)
        assertEquals(listOf(row), database.passwordEntryDao().getAllByMdbxDatabaseIdSync(f.databaseId))
    }
}
