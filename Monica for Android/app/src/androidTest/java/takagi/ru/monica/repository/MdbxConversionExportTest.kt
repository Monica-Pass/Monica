package takagi.ru.monica.repository

import app.keemobile.kotpass.cryptography.EncryptedValue
import app.keemobile.kotpass.database.*
import app.keemobile.kotpass.models.Group
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.autofill_ng.MdbxAutofillFixture
import takagi.ru.monica.credentialexchange.*
import takagi.ru.monica.data.BackupPreferences
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.transfer.*
import takagi.ru.monica.utils.WebDavHelper

class MdbxConversionExportTest : MdbxAutofillFixture() {
    override val useAppDatabaseForNativeWriters = true
    private val archivePassword = "Synthetic-export-only!"
    private val wrapped = """{"data":{"entry":{"id":17,"username":"wrapped-user","password":"literal-password","website":"https://example.invalid","loginType":0},"customFields":[{"label":"Recovery","value":"synthetic-field","isProtected":true}]}}"""

    @Test fun wrappedLoginAliasesAndNativeDirectorySurviveZipAndKdbx() = runBlocking {
        SessionManager.markUnlocked(); Mdbx2NativeReadSessions.updateForeground(true)
        val f = fixture(payload = wrapped)
        val selected = ImportDestination(ImportDestinationKind.MDBX, f.databaseId)
        val snapshot = DatabaseExportSnapshotLoader(context).load(selected, BackupPreferences(includeImages = false))
        assertEquals("wrapped-user", snapshot.passwords.single().username)
        assertEquals("Synthetic folder", snapshot.categories[snapshot.passwords.single().categoryId])
        assertEquals("synthetic-field", snapshot.fields.values.single().single().value)
        assertTrue(snapshot.fields.values.single().single().isProtected)
        val zip = DatabaseArchiveExporter(context).prepare(selected, BackupPreferences(includeImages = false), archivePassword).first
        try {
            val restored = WebDavHelper(context).restoreFromBackupFile(zip, archivePassword,
                restoreMonicaConfig = false, importDataOnly = true).getOrThrow()
            val row = restored.content.passwords.single()
            assertEquals("wrapped-user", row.username)
            assertEquals("literal-password", security.decryptDataIfMonicaCiphertext(row.password))
            val field = restored.content.customFieldsMap.getValue(row.id).single()
            assertEquals("Recovery", field.title); assertEquals("synthetic-field", field.value); assertTrue(field.isProtected)
        } finally { zip.delete() }
        val kdbx = DatabaseKdbxExporter(context).prepare(selected, archivePassword, TransferProgressReporter.None).first
        try {
            val independent = kdbx.inputStream().use { KeePassDatabase.decode(it, Credentials.from(EncryptedValue.fromString(archivePassword))) }
            fun rows(group: Group): List<app.keemobile.kotpass.models.Entry> = group.entries + group.groups.flatMap(::rows)
            val row = rows(independent.content.group).single()
            assertEquals("wrapped-user", row.fields.getValue("UserName").content)
            assertEquals("literal-password", row.fields.getValue("Password").content)
            assertEquals("synthetic-field", row.fields.getValue("Recovery").content)
            assertEquals("Synthetic folder", independent.content.group.groups.single().name)
        } finally { kdbx.delete() }
    }

    @Test fun unknownLoginExtensionRefusesLossyConversionButPreservesSource() = runBlocking {
        SessionManager.markUnlocked(); Mdbx2NativeReadSessions.updateForeground(true)
        val f = fixture(payload = """{"username":"known","password":"synthetic","future_extension":{"value":9007199254740993}}""")
        val before = f.file.readBytes()
        val result = runCatching { DatabaseExportSnapshotLoader(context).load(
            ImportDestination(ImportDestinationKind.MDBX, f.databaseId), BackupPreferences(includeImages = false)) }
        assertTrue(result.isFailure)
        val vault = uniffi.mdbx_ffi.openVault(f.file.path, vaultPassword, "verify-preserved-extension")
        try { assertTrue(vault.getObject(f.folderId, f.objectId)!!.payloadJson.contains("9007199254740993")) }
        finally { vault.close() }
        assertTrue(before.isNotEmpty())
    }

    @Test fun wrapperExtrasAndInvalidBooleanCannotDisappearInConversion() = runBlocking {
        SessionManager.markUnlocked(); Mdbx2NativeReadSessions.updateForeground(true)
        for (payload in listOf(
            """{"data":{"entry":{"id":1,"username":"known","password":"synthetic"},"future":{"value":42}}}""",
            """{"username":"known","password":"synthetic","is_favorite":"maybe"}""",
            """{"username":"known","password":"synthetic","sort_order":9223372036854775807}""")) {
            val f = fixture(payload = payload)
            assertTrue(runCatching { DatabaseExportSnapshotLoader(context).load(
                ImportDestination(ImportDestinationKind.MDBX, f.databaseId), BackupPreferences(includeImages = false)) }.isFailure)
        }
    }

    @Test fun nativeNestedAndEmptyFoldersRemainRealKdbxGroups() = runBlocking {
        SessionManager.markUnlocked(); Mdbx2NativeReadSessions.updateForeground(true)
        val f = fixture(payload = wrapped)
        val nested = java.util.UUID.randomUUID().toString()
        val empty = java.util.UUID.randomUUID().toString()
        val vault = uniffi.mdbx_ffi.openVault(f.file.path, vaultPassword, "nested-export-fixture")
        try {
            vault.executeWriteOperation(java.util.UUID.randomUUID().toString(), "nested-export", listOf(
                uniffi.mdbx_ffi.MdbxWriteCommand.CreateProjectWithParent(nested, "Nested", f.folderId),
                uniffi.mdbx_ffi.MdbxWriteCommand.CreateProjectWithParent(empty, "Empty", nested),
                uniffi.mdbx_ffi.MdbxWriteCommand.MoveEntry(f.objectId, f.folderId, nested)))
        } finally { vault.close() }
        val kdbx = DatabaseKdbxExporter(context).prepare(ImportDestination(ImportDestinationKind.MDBX, f.databaseId),
            archivePassword, TransferProgressReporter.None).first
        try {
            val independent = kdbx.inputStream().use { KeePassDatabase.decode(it, Credentials.from(EncryptedValue.fromString(archivePassword))) }
            val root = independent.content.group.groups.single()
            assertEquals("Synthetic folder", root.name)
            assertEquals("Nested", root.groups.single().name)
            assertEquals("wrapped-user", root.groups.single().entries.single().fields.getValue("UserName").content)
            assertEquals("Empty", root.groups.single().groups.single().name)
            assertTrue(root.groups.single().groups.single().entries.isEmpty())
        } finally { kdbx.delete() }
    }
}
