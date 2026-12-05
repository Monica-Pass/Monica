package takagi.ru.monica.repository

import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.autofill_ng.MdbxAutofillFixture
import takagi.ru.monica.data.*
import takagi.ru.monica.security.SessionManager
import uniffi.mdbx_ffi.*
import java.io.File
import java.util.UUID

class MdbxGapClosureTest : MdbxAutofillFixture() {
    private suspend fun external(f: Fixture): android.net.Uri {
        val uri = StaleSizeContentProvider.uriFor(InstrumentationRegistry.getInstrumentation().context, false)
        context.contentResolver.call(uri, "write-fault", "disabled", null)
        val snapshot = File(context.cacheDir, "gap-setup-${UUID.randomUUID()}.mdbx")
        try {
            createPortableBackup(f.file.path, snapshot.path)
            context.contentResolver.openOutputStream(uri, "wt")!!.use { out -> snapshot.inputStream().use { it.copyTo(out) } }
        } finally { snapshot.delete() }
        val source = database.localMdbxDatabaseDao().getDatabaseById(f.databaseId)!!
        database.localMdbxDatabaseDao().updateDatabase(source.copy(sourceType=MdbxSourceType.LOCAL_EXTERNAL.name,
            filePath=uri.toString(), workingCopyPath=f.file.path, lastSyncStatus=MdbxSyncStatus.IN_SYNC.name))
        return uri
    }
    private fun <T> published(uri: android.net.Uri, action: (MdbxVault) -> T): T {
        val file=File(context.cacheDir,"gap-independent-${UUID.randomUUID()}.mdbx")
        try {
            context.contentResolver.openInputStream(uri)!!.use { input -> file.outputStream().use { input.copyTo(it) } }
            val v=openVault(file.path,vaultPassword,"gap-published")
            return try { action(v) } finally { v.close() }
        } finally { listOf(file,File(file.path+"-wal"),File(file.path+"-shm")).forEach { it.delete() } }
    }
    private fun unlock() { SessionManager.markUnlocked(); Mdbx2NativeReadSessions.updateForeground(true) }
    private fun repository() = Mdbx2Repository(context, database.localMdbxDatabaseDao(), security,
        database.passwordEntryDao(), database.secureItemDao(), database.customFieldDao())
    private fun <T> peer(f: Fixture, action: (MdbxVault) -> T): T {
        val v = openVault(f.file.path, vaultPassword, "gap-independent")
        return try { action(v) } finally { v.close() }
    }

    @Test fun genericNewRetryAfterRealPublicationFailureCreatesOnlyOneObject() = runBlocking {
        unlock(); val f = fixture(); val repo = repository()
        val uri = StaleSizeContentProvider.uriFor(InstrumentationRegistry.getInstrumentation().context, false)
        val resolver = context.contentResolver
        val snapshot = File(context.cacheDir, "gap-${UUID.randomUUID()}.mdbx")
        fun fault(value: Boolean) { resolver.call(uri, "write-fault", if (value) "enabled" else "disabled", null) }
        try {
            fault(false); createPortableBackup(f.file.path, snapshot.path)
            resolver.openOutputStream(uri, "wt")!!.use { output -> snapshot.inputStream().use { it.copyTo(output) } }
            val source = requireNotNull(database.localMdbxDatabaseDao().getDatabaseById(f.databaseId))
            database.localMdbxDatabaseDao().updateDatabase(source.copy(sourceType=MdbxSourceType.LOCAL_EXTERNAL.name,
                filePath=uri.toString(), workingCopyPath=f.file.path, lastSyncStatus=MdbxSyncStatus.IN_SYNC.name))
            val before = peer(f) { it.diagnosticsSummary().commitCount }
            fault(true)
            assertTrue(runCatching { repo.saveNativeObject(f.databaseId, null, "One durable create", "login", LOGIN,
                targetCollectionId=f.folderId) }.isFailure)
            assertEquals(before+1uL, peer(f) { it.diagnosticsSummary().commitCount })
            val first = peer(f) { readMdbxNativeBrowser(it).objects.values.single { it.title=="One durable create" }.id }
            fault(false)
            val recovered = repo.saveNativeObject(f.databaseId, null, "One durable create", "login", LOGIN,
                targetCollectionId=f.folderId)
            assertEquals(first, recovered)
            assertEquals(before+1uL, peer(f) { it.diagnosticsSummary().commitCount })
            assertEquals(MdbxSyncStatus.IN_SYNC.name, database.localMdbxDatabaseDao().getDatabaseById(f.databaseId)!!.lastSyncStatus)
            val exported = File(context.cacheDir,"gap-published-${UUID.randomUUID()}.mdbx")
            try {
                resolver.openInputStream(uri)!!.use { input -> exported.outputStream().use { input.copyTo(it) } }
                val v=openVault(exported.path,vaultPassword,"independent-published")
                try { assertEquals(first, readMdbxNativeBrowser(v).objects.values.single { it.title=="One durable create" }.id) }
                finally { v.close() }
            } finally { exported.delete() }
        } finally { fault(false); resolver.delete(uri,null,null); snapshot.delete(); Mdbx2NativeReadSessions.clear() }
    }

    @Test fun genericEditorCannotCommitAfterBackgroundWhileReadingUpload() = runBlocking {
        unlock(); val f=fixture(); val entered=CompletableDeferred<Unit>(); val release=CompletableDeferred<Unit>()
        val before=peer(f) { it.diagnosticsSummary().commitCount }
        val upload=NativeApiTokenUpload("synthetic.txt","text/plain",1) { entered.complete(Unit); release.await(); byteArrayOf(1).inputStream() }
        val result=async(Dispatchers.IO) { runCatching { repository().saveNativeObject(f.databaseId,null,"Blocked","login",LOGIN,listOf(upload),targetCollectionId=f.folderId) } }
        entered.await(); Mdbx2NativeReadSessions.updateForeground(false); SessionManager.markLocked(); release.complete(Unit)
        assertTrue(result.await().isFailure)
        assertEquals(before,peer(f) { it.diagnosticsSummary().commitCount })
    }

    @Test fun borrowedSourceChangeDoesNotClearOriginalJournal() = runBlocking {
        unlock(); val f=fixture(); val other=fixture(); val sessions=Mdbx2VaultSessionExecutor(context,database.localMdbxDatabaseDao(),security)
        val journal=MdbxOperationJournal(context,security,"password"); val operationId=UUID.randomUUID().toString()
        val source=database.localMdbxDatabaseDao().getDatabaseById(f.databaseId)!!
        try {
            val result=runCatching { sessions.withMutatingVault(f.databaseId) { s,v ->
                val p=MdbxOperationJournal.Pending(MdbxOperationJournal.source(s),v.info().vaultId,"request",operationId,emptyList(),"revision","commands")
                journal.write(f.databaseId,p)
                v.commitNativeOperation(v.getVaultRevision(),"source-swap",listOf(MdbxWriteCommand.CreateProject(UUID.randomUUID().toString(),"Synthetic")),operationId=operationId)
                database.localMdbxDatabaseDao().updateDatabase(source.copy(filePath=other.file.path))
                journal.complete(f.databaseId,operationId)
            } }
            assertTrue(result.isFailure)
            assertEquals(operationId,journal.read(f.databaseId)?.operationId)
            assertNotNull(peer(f) { it.getOperationReceipt(operationId) })
        } finally {
            database.localMdbxDatabaseDao().updateDatabase(source)
            journal.read(f.databaseId)?.let { journal.complete(f.databaseId,it.operationId) }
        }
    }

    @Test fun ordinaryEditorRetryPublishesCommittedReceiptBeforeClearingJournal() = runBlocking {
        unlock(); val f=fixture(); val uri=external(f)
        val editor=MdbxPasswordEditor(context,database,security); val lease=editor.begin()
        val journal=MdbxOperationJournal(context,security,"password")
        val draft=PasswordEntry(title="Durable ordinary create",username="synthetic",password="synthetic-new",website="",
            mdbxDatabaseId=f.databaseId,mdbxFolderId=f.folderId)
        val before=peer(f) { it.diagnosticsSummary().commitCount }
        try {
            context.contentResolver.call(uri,"write-fault","enabled",null)
            assertTrue(runCatching { editor.save(f.databaseId,listOf(draft to emptyList())) }.isFailure)
            val pending=checkNotNull(journal.read(f.databaseId))
            assertNotNull(peer(f) { it.getOperationReceipt(pending.operationId) })
            assertNull(published(uri) { it.getObjectSummary(pending.targets.single().objectId) })
            context.contentResolver.call(uri,"write-fault","disabled",null)
            val saved=editor.save(f.databaseId,listOf(draft to emptyList())).single()
            assertEquals(pending.targets.single().objectId,saved.replicaGroupId)
            assertEquals(before+1uL,peer(f) { it.diagnosticsSummary().commitCount })
            assertNull(journal.read(f.databaseId))
            assertNotNull(published(uri) { it.getOperationReceipt(pending.operationId) })
            assertEquals(MdbxSyncStatus.IN_SYNC.name,database.localMdbxDatabaseDao().getDatabaseById(f.databaseId)!!.lastSyncStatus)
        } finally { lease.close(); context.contentResolver.call(uri,"write-fault","disabled",null); context.contentResolver.delete(uri,null,null) }
    }

    @Test fun failedPostCommitConnectionCheckKeepsDurablePublicationPending() = runBlocking {
        unlock(); val f=fixture(); val uri=external(f)
        val sessions=Mdbx2VaultSessionExecutor(context,database.localMdbxDatabaseDao(),security)
        val operation=UUID.randomUUID().toString()
        try {
            assertTrue(runCatching { sessions.withMutatingVault(f.databaseId) { _,v ->
                v.commitNativeOperation(v.getVaultRevision(),"checkpoint-failure",
                    listOf(MdbxWriteCommand.CreateProject(UUID.randomUUID().toString(),"Synthetic")),operationId=operation)
                // Real connection loss after a successful native transaction, before the executor's checkpoint.
                v.close()
            } }.isFailure)
            assertNotNull(peer(f) { it.getOperationReceipt(operation) })
            assertEquals(MdbxSyncStatus.PENDING_UPLOAD.name,database.localMdbxDatabaseDao().getDatabaseById(f.databaseId)!!.lastSyncStatus)
            assertNull(published(uri) { it.getOperationReceipt(operation) })
            sessions.flushExternalWorkingCopy(f.databaseId,onlyIfPending=true)
            assertNotNull(published(uri) { it.getOperationReceipt(operation) })
        } finally { context.contentResolver.delete(uri,null,null) }
    }

    @Test fun sourceChangeBeforeReceiptAcknowledgementRetainsJournal() = runBlocking {
        unlock(); val f=fixture(); val other=fixture()
        val sessions=Mdbx2VaultSessionExecutor(context,database.localMdbxDatabaseDao(),security)
        val journal=MdbxOperationJournal(context,security,"password")
        val source=database.localMdbxDatabaseDao().getDatabaseById(f.databaseId)!!
        val operation=UUID.randomUUID().toString()
        try {
            sessions.withMutatingVault(f.databaseId) { s,v ->
                journal.write(f.databaseId,MdbxOperationJournal.Pending(MdbxOperationJournal.source(s),v.info().vaultId,"request",operation,emptyList(),"revision","commands"))
                v.commitNativeOperation(v.getVaultRevision(),"ack-race",listOf(MdbxWriteCommand.CreateProject(UUID.randomUUID().toString(),"Synthetic")),operationId=operation)
            }
            database.localMdbxDatabaseDao().updateDatabase(source.copy(filePath=other.file.path))
            assertTrue(runCatching { journal.finish(sessions,f.databaseId,operation,{}) { _,_,_ -> Unit } }.isFailure)
            assertEquals(operation,journal.read(f.databaseId)?.operationId)
        } finally {
            database.localMdbxDatabaseDao().updateDatabase(source)
            journal.read(f.databaseId)?.let { journal.complete(f.databaseId,it.operationId) }
        }
    }

    @Test fun externalMergeRefreshesBaselineBeforeImmediateSecondEdit() = runBlocking {
        unlock(); val f=fixture(); val uri=external(f)
        val row=PasswordEntry(title="Synthetic",username="",password=security.encryptData(""),website="",mdbxDatabaseId=f.databaseId,replicaGroupId=f.objectId)
        val stored=row.copy(id=database.passwordEntryDao().insertPasswordEntry(row))
        val editor=MdbxPasswordEditor(context,database,security); val lease=editor.begin()
        val remote=File(context.cacheDir,"gap-peer-${UUID.randomUUID()}.mdbx")
        val upload=File(context.cacheDir,"gap-peer-upload-${UUID.randomUUID()}.mdbx")
        try {
            val loaded=editor.load(stored)
            context.contentResolver.openInputStream(uri)!!.use { input -> remote.outputStream().use { input.copyTo(it) } }
            val v=openVault(remote.path,vaultPassword,"gap-independent-editor")
            val remoteFolder=UUID.randomUUID().toString()
            try { v.executeWriteOperation(UUID.randomUUID().toString(),"independent-edit",listOf(MdbxWriteCommand.CreateProject(remoteFolder,"Peer folder"))) }
            finally { v.close() }
            createPortableBackup(remote.path,upload.path)
            context.contentResolver.openOutputStream(uri,"wt")!!.use { out -> upload.inputStream().use { it.copyTo(out) } }
            val first=editor.save(f.databaseId,listOf(loaded.copy(password="first") to emptyList())).single()
            assertNotNull(peer(f) { it.getCollectionSummary(remoteFolder) })
            // A baseline captured before merge would now fail the native revision guard.
            val second=editor.save(f.databaseId,listOf(first.copy(password="second") to emptyList())).single()
            assertEquals("second",security.decryptData(second.password))
            assertTrue(published(uri) { readMdbxNativeObject(it,f.objectId).payload.contains("second") })
        } finally { lease.close(); context.contentResolver.delete(uri,null,null)
            listOf(remote,upload,File(remote.path+"-wal"),File(remote.path+"-shm")).forEach { it.delete() } }
    }

    @Test fun notAppliedFromChangedSourceCannotDiscardRecovery() = runBlocking {
        unlock(); val f=fixture(); val other=fixture()
        val sessions=Mdbx2VaultSessionExecutor(context,database.localMdbxDatabaseDao(),security)
        val journal=MdbxOperationJournal(context,security,"password")
        val source=database.localMdbxDatabaseDao().getDatabaseById(f.databaseId)!!
        val operation=UUID.randomUUID().toString()
        try {
            assertTrue(runCatching { sessions.withMutatingVault(f.databaseId) { s,v ->
                val pending=MdbxOperationJournal.Pending(MdbxOperationJournal.source(s),v.info().vaultId,"request",operation,emptyList(),"revision","commands")
                journal.write(f.databaseId,pending)
                journal.commit(f.databaseId,pending,true,{}) {
                    runBlocking { database.localMdbxDatabaseDao().updateDatabase(source.copy(filePath=other.file.path)) }
                    throw MdbxNativeWriteNotApplied(MdbxNativeWriteFailureCode.VALIDATION)
                }
            } }.isFailure)
            assertEquals(operation,journal.read(f.databaseId)?.operationId)
            assertNull(peer(f) { it.getOperationReceipt(operation) })
        } finally { database.localMdbxDatabaseDao().updateDatabase(source)
            journal.read(f.databaseId)?.let { journal.complete(f.databaseId,it.operationId) } }
    }
}
