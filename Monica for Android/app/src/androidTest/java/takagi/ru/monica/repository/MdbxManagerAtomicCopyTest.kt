package takagi.ru.monica.repository

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.credentialexchange.TransferFixture
import uniffi.mdbx_ffi.*
import java.util.UUID

class MdbxManagerAtomicCopyTest {
    @Test fun copiedNoteReferencesNewAttachmentAndReopensIndependently() = runBlocking {
        val f = TransferFixture()
        val bytes = ByteArray(9*1024*1024) { (it%251).toByte() }
        try {
            val source = f.mdbx(); val target = f.mdbx()
            val sourcePath = f.db.localMdbxDatabaseDao().getDatabaseById(source.databaseId)!!.filePath
            val targetPath = f.db.localMdbxDatabaseDao().getDatabaseById(target.databaseId)!!.filePath
            val oldAsset = UUID.randomUUID().toString()
            val id = openVault(sourcePath, "Synthetic transfer fixture password", "reference-source").use { vault ->
                val folder = Mdbx2VaultSessionExecutor.rootProjectId(vault.info().vaultId)
                val payload = """{"data":{"item":{"storagePath":"mdbx:$oldAsset"}},"content":"![file](mdbx:$oldAsset)","opaque":{"storagePath":"mdbx:$oldAsset","large":900719925474099312345}}"""
                val id = UUID.randomUUID().toString()
                vault.commitNativeOperation(vault.getVaultRevision(), "reference-fixture", listOf(
                    MdbxWriteCommand.CreateObject(id,folder,"note","Synthetic note",payload,1u)),listOf(
                    MdbxAttachmentBatchCommand.Create(oldAsset,folder,id,"note.bin",null,bytes)),
                    limits=mdbxExternalWriteLimits(),externalContent=true)
                id
            }
            val repo = DatabaseManagerRepository(f.context).mdbx
            val capture = repo.managerCapture(source.databaseId,id)
            try {
                val copied = repo.managerCopy(target.databaseId,capture,null)
                repo.managerVerifyCopy(target.databaseId,copied,capture,null,mutableMapOf())
                Mdbx2NativeReadSessions.clear()
                openVault(targetPath,"Synthetic transfer fixture password","reference-independent").use { vault ->
                    val item=vault.getObjectSummary(copied)!!
                    val attachment=vault.listAttachments(item.collectionId,copied).single { !it.deleted }
                    assertNotEquals(oldAsset,attachment.attachmentId)
                    assertArrayEquals(bytes,vault.readAttachmentContent(attachment.attachmentId,64uL*1024uL*1024uL))
                    val payload=kotlinx.serialization.json.Json.parseToJsonElement(readMdbxNativeObject(vault,copied).payload)
                        as kotlinx.serialization.json.JsonObject
                    val data=payload["data"] as kotlinx.serialization.json.JsonObject
                    val nested=data["item"] as kotlinx.serialization.json.JsonObject
                    assertEquals(kotlinx.serialization.json.JsonPrimitive("mdbx:"+attachment.attachmentId),nested["storagePath"])
                    assertEquals(kotlinx.serialization.json.JsonPrimitive("![file](mdbx:${attachment.attachmentId})"),payload["content"])
                    val original=kotlinx.serialization.json.Json.parseToJsonElement(capture.payload) as kotlinx.serialization.json.JsonObject
                    assertEquals(original["opaque"],payload["opaque"])
                }
            } finally { capture.clear() }
        } finally { bytes.fill(0); f.close() }
    }
    @org.junit.Test fun futureSchemaCopyIncludesAssetsInOneCommit() = kotlinx.coroutines.runBlocking {
        val f = takagi.ru.monica.credentialexchange.TransferFixture()
        try {
            val source = f.mdbx(); val target = f.mdbx()
            val sourcePath = f.db.localMdbxDatabaseDao().getDatabaseById(source.databaseId)!!.filePath
            val targetPath = f.db.localMdbxDatabaseDao().getDatabaseById(target.databaseId)!!.filePath
            val id = uniffi.mdbx_ffi.openVault(sourcePath, "Synthetic transfer fixture password", "future-source").use { vault ->
                val folder = Mdbx2VaultSessionExecutor.rootProjectId(vault.info().vaultId)
                val created = vault.createObject(folder, "com.example.future", "Future object", """{"exact":900719925474099312345,"unknown":[null,""]}""", 17u).objectId
                vault.executeAttachmentBatch(java.util.UUID.randomUUID().toString(), listOf(
                    uniffi.mdbx_ffi.MdbxAttachmentBatchCommand.Create(java.util.UUID.randomUUID().toString(), folder, created,
                        "future.bin", "application/octet-stream", byteArrayOf(1, 2, 3))))
                created
            }
            val repo = DatabaseManagerRepository(f.context).mdbx
            val before = uniffi.mdbx_ffi.openVault(targetPath, "Synthetic transfer fixture password", "future-observer").use { it.diagnosticsSummary().commitCount }
            val capture = repo.managerCapture(source.databaseId, id)
            try {
                val copied = repo.managerCopy(target.databaseId, capture, null)
                repo.managerVerifyCopy(target.databaseId, copied, capture, null, mutableMapOf())
                uniffi.mdbx_ffi.openVault(targetPath, "Synthetic transfer fixture password", "future-observer").use { vault ->
                    org.junit.Assert.assertEquals(before + 1uL, vault.diagnosticsSummary().commitCount)
                    org.junit.Assert.assertEquals(17u, vault.getObjectSummary(copied)!!.payloadSchemaVersion)
                    org.junit.Assert.assertEquals(1, vault.listAttachments(vault.getObjectSummary(copied)!!.collectionId, copied).size)
                }
            } finally { capture.clear() }
        } finally { f.close() }
    }
    @Test fun objectLabelsAndAttachmentsCommitOnceAndRetryKeepsPeerChanges() = runBlocking {
        val f = TransferFixture()
        try {
            val from = f.mdbx(); val to = f.mdbx()
            val repo = DatabaseManagerRepository(f.context)
            val sourcePath = f.db.localMdbxDatabaseDao().getDatabaseById(from.databaseId)!!.filePath
            val targetPath = f.db.localMdbxDatabaseDao().getDatabaseById(to.databaseId)!!.filePath
            val id = openVault(sourcePath, "Synthetic transfer fixture password", "manager-source").use { vault ->
                val root = Mdbx2VaultSessionExecutor.rootProjectId(vault.info().vaultId)
                val entry = vault.createObject(root, "com.example.precise", f.prefix,
                    """{"future":{"counter":900719925474099312345,"empty":null},"array":[false,"",{}]}""", 1u)
                val label = vault.createObjectLabel(root, "synthetic label", """{"future":true}""", 8u)
                vault.assignObjectLabel(entry.objectId, label.labelId)
                vault.executeAttachmentBatch(UUID.randomUUID().toString(), listOf(MdbxAttachmentBatchCommand.Create(
                    UUID.randomUUID().toString(), root, entry.objectId, "synthetic.bin", "application/octet-stream", byteArrayOf(1,2,3,4))))
                entry.objectId
            }
            Mdbx2NativeReadSessions.clear()
            val captured = repo.mdbx.managerCapture(from.databaseId, id)
            try {
                val before = openVault(targetPath, "Synthetic transfer fixture password", "manager-observer").use { it.diagnosticsSummary().commitCount }
                val copied = repo.mdbx.managerCopy(to.databaseId, captured, null)
                openVault(targetPath, "Synthetic transfer fixture password", "manager-peer").use { vault ->
                    assertEquals(before + 1uL, vault.diagnosticsSummary().commitCount)
                    verifyMdbxManagerObject(vault, copied, captured, Mdbx2VaultSessionExecutor.rootProjectId(vault.info().vaultId))
                    val current = vault.getObjectSummary(copied)!!
                    vault.executeWriteOperation(UUID.randomUUID().toString(), "peer-after-copy", listOf(
                        MdbxWriteCommand.UpdateEntry(copied, current.collectionId, current.objectTypeId, "peer title", """{"peer":true}""")))
                }
                // Recreate repository and journal after native commit, before the source step.
                val reopened = DatabaseManagerRepository(f.context)
                assertEquals(copied, reopened.mdbx.managerCopy(to.databaseId, captured, null))
                openVault(targetPath, "Synthetic transfer fixture password", "manager-observer").use { vault ->
                    assertEquals(before + 2uL, vault.diagnosticsSummary().commitCount)
                    assertEquals("peer title", vault.getObjectSummary(copied)!!.title)
                    assertEquals(1, readMdbxNativeBrowser(vault).objects.size)
                }
                val verification = runCatching { reopened.mdbx.managerVerifyCopy(to.databaseId, copied, captured, null, mutableMapOf()) }
                assertTrue("Changed target cannot authorize source deletion", verification.isFailure)
                assertNotNull(reopened.mdbx.nativeBrowser(from.databaseId).objects[id])
                reopened.mdbx.managerCompleteCopy(to.databaseId, copied)
            } finally { captured.clear() }
        } finally { f.close() }
    }

    @Test fun rejectedCompositeDoesNotLeaveAnObjectOrCommit() = runBlocking {
        val f = TransferFixture()
        try {
            val target = f.mdbx()
            val path = f.db.localMdbxDatabaseDao().getDatabaseById(target.databaseId)!!.filePath
            openVault(path, "Synthetic transfer fixture password", "manager-rollback").use { vault ->
                val root = Mdbx2VaultSessionExecutor.rootProjectId(vault.info().vaultId)
                val before = vault.diagnosticsSummary().commitCount
                val id = UUID.randomUUID().toString()
                val result = runCatching {
                    vault.commitNativeOperation(vault.getVaultRevision(), "invalid-composite", listOf(
                        MdbxWriteCommand.CreateEntry(id, root, "note", f.prefix, "{}")), listOf(
                        MdbxAttachmentBatchCommand.Create(UUID.randomUUID().toString(), root,
                            UUID.randomUUID().toString(), "missing-owner.bin", null, byteArrayOf(1))))
                }
                assertTrue(result.isFailure)
                assertNull(vault.getObjectSummary(id))
                assertEquals(before, vault.diagnosticsSummary().commitCount)
            }
        } finally { f.close() }
    }
}
