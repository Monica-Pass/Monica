package takagi.ru.monica.repository

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.credentialexchange.TransferFixture
import takagi.ru.monica.steam.data.SteamMdbxAccountStore
import uniffi.mdbx_ffi.*
import java.util.UUID

class MdbxNativeSteamEditorTest {
    private val raw = """{"steamid":"76561198000000001","account_name":"synthetic-steam","shared_secret":"AAECAwQFBgcICQoLDA0ODxAREhM=","identity_secret":null,"Session":{"SteamID":76561198000000001,"future":{"exact":900719925474099312345,"empty":null}},"future":[null,900719925474099312345]}"""

    @Test fun realStoreNoopRenameSessionRefreshAndStaleFormPreserveNativeData() = runBlocking {
        val f = TransferFixture()
        try {
            val target = f.mdbx(); val path = f.db.localMdbxDatabaseDao().getDatabaseById(target.databaseId)!!.filePath
            val id = UUID.randomUUID().toString()
            val initial = openVault(path, "Synthetic transfer fixture password", "steam-peer").use { vault ->
                vault.executeWriteOperation(UUID.randomUUID().toString(), "steam-fixture", listOf(MdbxWriteCommand.CreateEntry(
                    id, Mdbx2VaultSessionExecutor.rootProjectId(vault.info().vaultId), "steam-mafile", "synthetic-steam", raw)))
                vault.diagnosticsSummary().commitCount
            }
            val store = SteamMdbxAccountStore(f.mdbx)
            val baseline = store.loadAccounts(target.databaseId).single()
            store.upsertAccount(target.databaseId, id, baseline.account)
            openVault(path, "Synthetic transfer fixture password", "steam-observer").use { assertEquals(initial, it.diagnosticsSummary().commitCount) }
            val renamed = store.upsertAccount(target.databaseId, id, baseline.account.copy(displayName = "Synthetic remark"))
            val updated = store.upsertAccount(target.databaseId, id, renamed.account.copy(accessToken = "synthetic-access", refreshToken = "synthetic-refresh"))
            assertEquals("synthetic-access", updated.account.accessToken)
            val count = openVault(path, "Synthetic transfer fixture password", "steam-observer").use { vault ->
                val value = Json.parseToJsonElement(vault.revealObjectWithLimits(id, MdbxObjectDisclosureLimits(4096u)).`object`!!.payloadJson).jsonObject
                val before = Json.parseToJsonElement(raw).jsonObject
                assertEquals(before["future"], value["future"])
                assertEquals(before["identity_secret"], value["identity_secret"])
                assertEquals(before["Session"]!!.jsonObject["future"], value["Session"]!!.jsonObject["future"])
                assertEquals(before["Session"]!!.jsonObject["SteamID"], value["Session"]!!.jsonObject["SteamID"])
                assertEquals(initial + 2uL, vault.diagnosticsSummary().commitCount)
                vault.diagnosticsSummary().commitCount
            }
            assertTrue(runCatching { store.upsertAccount(target.databaseId, id, baseline.account.copy(displayName = "stale")) }.isFailure)
            openVault(path, "Synthetic transfer fixture password", "steam-observer").use { assertEquals(count, it.diagnosticsSummary().commitCount) }
        } finally { f.close() }
    }

    @Test fun wrapperExtensionsSurviveAndCommittedRetryCannotOverwritePeer() = runBlocking {
        val f = TransferFixture()
        try {
            val target = f.mdbx(); val path = f.db.localMdbxDatabaseDao().getDatabaseById(target.databaseId)!!.filePath
            val id = UUID.randomUUID().toString()
            val wrapper = JsonObject(mapOf("mafile_json" to JsonPrimitive(raw), "future" to Json.parseToJsonElement("[900719925474099312345,null]"))).toString()
            openVault(path, "Synthetic transfer fixture password", "steam-peer").use { vault ->
                vault.executeWriteOperation(UUID.randomUUID().toString(), "steam-fixture", listOf(MdbxWriteCommand.CreateEntry(
                    id, Mdbx2VaultSessionExecutor.rootProjectId(vault.info().vaultId), "steam-mafile", "synthetic-steam", wrapper)))
            }
            val store = SteamMdbxAccountStore(f.mdbx)
            val before = store.loadAccounts(target.databaseId).single()
            store.upsertAccount(target.databaseId, id, before.account.copy(displayName = "Changed"))
            val count = openVault(path, "Synthetic transfer fixture password", "steam-peer").use { vault ->
                val native = vault.revealObjectWithLimits(id, MdbxObjectDisclosureLimits(8192u)).`object`!!
                assertEquals(Json.parseToJsonElement(wrapper).jsonObject["future"], Json.parseToJsonElement(native.payloadJson).jsonObject["future"])
                vault.executeWriteOperation(UUID.randomUUID().toString(), "peer-edit", listOf(MdbxWriteCommand.UpdateEntry(
                    id, native.collectionId, native.objectTypeId, "Peer title", native.payloadJson)))
                vault.diagnosticsSummary().commitCount
            }
            SteamMdbxAccountStore(DatabaseManagerRepository(f.context).mdbx)
                .upsertAccount(target.databaseId, id, before.account.copy(displayName = "Changed"))
            openVault(path, "Synthetic transfer fixture password", "steam-observer").use { vault ->
                assertEquals(count, vault.diagnosticsSummary().commitCount)
                assertEquals("Peer title", vault.getObjectSummary(id)!!.title)
            }
        } finally { f.close() }
    }

    @Test fun nativeArrayRelationsPreventCopyBeforeCreatingDestination() = runBlocking {
        val f = TransferFixture()
        try {
            val target = f.mdbx(); val path = f.db.localMdbxDatabaseDao().getDatabaseById(target.databaseId)!!.filePath
            openVault(path, "Synthetic transfer fixture password", "reference-test").use { vault ->
                val id = vault.createObject(Mdbx2VaultSessionExecutor.rootProjectId(vault.info().vaultId), "login", "Reference",
                    """{"passkey_bindings":[{"id":"external-identity"}]}""", 1u).objectId
                val captured = captureMdbxManagerObject(vault, id)
                try {
                    val count = vault.diagnosticsSummary().commitCount
                    assertTrue(runCatching { copyMdbxManagerObjectAtomic(vault, captured, null) }.isFailure)
                    assertEquals(count, vault.diagnosticsSummary().commitCount)
                } finally { captured.clear() }
            }
        } finally { f.close() }
    }
}
