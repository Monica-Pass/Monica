package takagi.ru.monica.repository

import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.autofill_ng.MdbxAutofillFixture
import takagi.ru.monica.data.MdbxUnlockMethod
import takagi.ru.monica.security.SessionManager
import uniffi.mdbx_ffi.*

class MdbxCompleteBackupTest : MdbxAutofillFixture() {
    private fun snapshotDeviceContext() = MdbxDeviceContext(MdbxDeviceAssurance.STANDARD, true, true, true)
    private fun repo() = Mdbx2Repository(context, database.localMdbxDatabaseDao(), security)
    private fun unlock() { SessionManager.markUnlocked(); Mdbx2NativeReadSessions.updateForeground(true) }

    @Test fun archiveRestoresCurrentAndSnapshotBlobsWithoutOriginalVault() = runBlocking {
        unlock()
        val f = fixture()
        val archive = File(context.cacheDir, "complete-${UUID.randomUUID()}.zip")
        val hidden = File(f.file.parentFile, "${f.file.name}.hidden-blobs")
        val sourceBlobs = File(f.file.path + ".blobs")
        val current = UUID.randomUUID().toString()
        val historical = UUID.randomUUID().toString()
        val bytes = ByteArray(9 * 1024 * 1024) { (it % 251).toByte() }
        var restored: File? = null
        val snapshot = openVault(f.file.path, vaultPassword, "complete-fixture").use { vault ->
            vault.commitNativeOperation(vault.getVaultRevision(), "fixture-blobs", emptyList(), listOf(
                MdbxAttachmentBatchCommand.Create(current, f.folderId, f.objectId, "current.bin", null, bytes),
                MdbxAttachmentBatchCommand.Create(historical, f.folderId, f.objectId, "history.bin", null, byteArrayOf(7,8,9))
            ), limits = mdbxExternalWriteLimits(), externalContent = true)
            val snap = vault.createManualSnapshot("Synthetic recovery", snapshotDeviceContext())
            vault.executeAttachmentBatch(UUID.randomUUID().toString(), listOf(MdbxAttachmentBatchCommand.Delete(historical)))
            snap.snapshotId
        }
        try {
            archive.outputStream().use { repo().exportCompleteBackup(f.databaseId, it) }
            Mdbx2NativeReadSessions.clear()
            assertTrue(sourceBlobs.renameTo(hidden))
            val file = archive.inputStream().use { repo().restoreCompleteBackup(it,
                MdbxVaultCredential(MdbxUnlockMethod.MASTER_PASSWORD, vaultPassword)) }
            restored = file
            openVault(file.path, vaultPassword, "independent-restore").use { vault ->
                assertArrayEquals(bytes, vault.readAttachmentContent(current, 64uL*1024uL*1024uL))
                assertTrue(vault.getAttachment(historical)!!.deleted)
                vault.restoreSnapshot(snapshot, snapshotDeviceContext())
                assertArrayEquals(byteArrayOf(7,8,9), vault.readAttachmentContent(historical, 1024uL))
            }
            // A new open must continue working after the extraction directory was removed.
            openVault(file.path, vaultPassword, "restore-reopen").use { vault ->
                assertArrayEquals(bytes, vault.readAttachmentContent(current, 64uL*1024uL*1024uL))
            }
        } finally {
            if (hidden.exists()) assertTrue(hidden.renameTo(sourceBlobs))
            restored?.let { repo().deleteOwnedVaultFile(it) }
            archive.delete(); bytes.fill(0)
        }
    }

    @Test fun missingOrCorruptBackupMembersNeverLeaveAnIndependentVault() = runBlocking {
        unlock(); val f = fixture()
        val archive = File(context.cacheDir, "complete-negative-${UUID.randomUUID()}.zip")
        val altered = File(context.cacheDir, "complete-altered-${UUID.randomUUID()}.zip")
        val owned = File(context.filesDir, "mdbx2")
        val before = owned.listFiles().orEmpty().map { it.name }.toSet()
        val bytes = ByteArray(9 * 1024 * 1024) { (it % 251).toByte() }
        try {
            openVault(f.file.path, vaultPassword, "complete-negative").use { vault ->
                vault.commitNativeOperation(vault.getVaultRevision(), "fixture-external-blob", emptyList(), listOf(
                    MdbxAttachmentBatchCommand.Create(UUID.randomUUID().toString(), f.folderId, f.objectId,
                        "synthetic.bin", null, bytes)
                ), limits = mdbxExternalWriteLimits(), externalContent = true)
            }
            archive.outputStream().use { repo().exportCompleteBackup(f.databaseId, it) }
            for (mode in listOf("missing-blob", "corrupt-blob", "missing-manifest", "corrupt-manifest")) {
                var changed = false
                java.util.zip.ZipInputStream(archive.inputStream()).use { input ->
                    java.util.zip.ZipOutputStream(altered.outputStream()).use { output ->
                        output.setLevel(0)
                        while (true) {
                            val entry = input.nextEntry ?: break
                            val isTarget = if (mode.endsWith("blob")) entry.name.contains(".blobs/")
                                else entry.name == "vault.mdbx.backup.json"
                            if (!changed && isTarget) {
                                changed = true
                                if (mode.startsWith("missing")) { input.closeEntry(); continue }
                                output.putNextEntry(java.util.zip.ZipEntry(entry.name))
                                val first = input.read(); check(first >= 0)
                                output.write(first xor 1); input.copyTo(output)
                            } else {
                                output.putNextEntry(java.util.zip.ZipEntry(entry.name)); input.copyTo(output)
                            }
                            output.closeEntry(); input.closeEntry()
                        }
                    }
                }
                assertTrue("Fixture must alter the intended member", changed)
                assertTrue("Invalid archive must fail: $mode", runCatching {
                    altered.inputStream().use { repo().restoreCompleteBackup(it,
                        MdbxVaultCredential(MdbxUnlockMethod.MASTER_PASSWORD, vaultPassword)) }
                }.isFailure)
                assertEquals(before, owned.listFiles().orEmpty().map { it.name }.toSet())
                assertTrue(f.file.isFile)
            }
        } finally { archive.delete(); altered.delete(); bytes.fill(0) }
    }


    @Test fun wrongCredentialNeverRegistersOrLeavesOwnedRestores() = runBlocking {
        unlock(); val f = fixture(); val archive = File(context.cacheDir, "complete-${UUID.randomUUID()}.zip")
        val owned = File(context.filesDir, "mdbx2")
        val before = owned.listFiles().orEmpty().map { it.name }.toSet()
        try {
            archive.outputStream().use { repo().exportCompleteBackup(f.databaseId, it) }
            assertTrue(runCatching { archive.inputStream().use { repo().restoreCompleteBackup(it,
                MdbxVaultCredential(MdbxUnlockMethod.MASTER_PASSWORD, "Wrong synthetic password")) } }.isFailure)
            assertEquals(before, owned.listFiles().orEmpty().map { it.name }.toSet())
            assertTrue(f.file.isFile)
        } finally { archive.delete() }
    }
}
