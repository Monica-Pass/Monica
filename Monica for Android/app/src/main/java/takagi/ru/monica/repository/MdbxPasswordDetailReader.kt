package takagi.ru.monica.repository

import android.content.Context
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.yield
import kotlinx.serialization.json.*
import takagi.ru.monica.data.CustomField
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.security.SecurityManager
import uniffi.mdbx_ffi.*
import java.util.UUID

/** One authorized object read; deliberately has no editor, recovery journal or Room writes. */
data class PasswordDetailSnapshot(val entry: PasswordEntry, val fields: List<CustomField>,
    val requireCurrent: () -> Unit = {}, val sourceIdentity: String? = null)
data class PasswordDetailGroupSnapshot(val members: List<PasswordDetailSnapshot>, val complete: Boolean)

internal class MdbxPasswordDetailReader(context: Context, private val db: PasswordDatabase,
    private val security: SecurityManager,
    private val readObject: (MdbxVault, String) -> MdbxNativeObjectDetail = ::readMdbxNativeObject) {
    private val sessions = Mdbx2VaultSessionExecutor(context, db.localMdbxDatabaseDao(), security)

    /** Runs after selected content is visible. Unknown projections remain explicit, never fabricated. */
    suspend fun group(primary: PasswordDetailSnapshot): PasswordDetailGroupSnapshot {
        primary.requireCurrent()
        val indexEpoch = MdbxPasswordGroupIndex.epoch()
        val groupId = primary.entry.passwordGroupId?.takeIf(String::isNotBlank)
            ?: return PasswordDetailGroupSnapshot(listOf(primary), true)
        val databaseId = requireNotNull(primary.entry.mdbxDatabaseId)
        val ref = requireNotNull(MdbxNativeReference.decode(primary.entry.mdbxNativeRef))
        val revision = sessions.withNativeReadVault(databaseId) { source, vault ->
            primary.requireCurrent()
            check(MdbxOperationJournal.source(source) == primary.sourceIdentity)
            ref.requireCurrent(databaseId, vault.info().vaultId, requireNotNull(vault.getObjectSummary(ref.objectId)))
            vault.getVaultRevision()
        }
        var members = sessions.withNativeReadVault(databaseId) { source, _ ->
            MdbxPasswordGroupIndex.members(source, revision, groupId)
        }
        if (members == null) {
            val summaries = sessions.withNativeReadVault(databaseId) { _, vault ->
                check(vault.getVaultRevision() == revision)
                readMdbxNativeBrowser(vault).objects.values.filter { it.type == "login" }
            }
            if (summaries.size > MdbxPasswordGroupIndex.MAX_OBJECTS)
                return PasswordDetailGroupSnapshot(listOf(primary), false)
            val relations = mutableListOf<Triple<String, UInt, String>>()
            // Release the native connection between objects, so cancellation and foreground reads can proceed.
            for (summary in summaries) {
                currentCoroutineContext().ensureActive(); primary.requireCurrent()
                val relation = if (summary.id == ref.objectId) buildJsonObject { put("password_group_id", groupId) }.toString()
                else sessions.withNativeReadVault(databaseId, MdbxTigaScope(MdbxTigaScopeType.ENTRY, summary.id)) { _, vault ->
                    check(vault.getVaultRevision() == revision)
                    val detail = readObject(vault, summary.id)
                    val payload = Json.parseToJsonElement(detail.payload).jsonObject
                    buildJsonObject { payload["password_group_id"]?.let { put("password_group_id", it) } }.toString()
                }
                relations += Triple(summary.id, summary.version, relation)
                yield()
            }
            members = sessions.withNativeReadVault(databaseId) { source, vault ->
                check(vault.getVaultRevision() == revision); primary.requireCurrent()
                MdbxPasswordGroupIndex.complete(source, revision, relations, indexEpoch)
                MdbxPasswordGroupIndex.members(source, revision, groupId)
            }
        }
        val ids = members ?: return PasswordDetailGroupSnapshot(listOf(primary), false)
        check(ref.objectId in ids)
        val identities = db.passwordEntryDao().getAllByMdbxDatabaseIdSync(databaseId).associateBy { row ->
            MdbxNativeReference.decode(row.mdbxNativeRef)?.objectId ?: row.replicaGroupId?.takeIf {
                runCatching { UUID.fromString(it) }.isSuccess
            } ?: mdbx2PhysicalEntryId(ref.vaultId, mdbxPasswordObjectId(row))
        }
        val loaded = ids.filter { it != ref.objectId }.mapNotNull { id -> identities[id]?.let { row ->
            load(row).also { check(it.entry.passwordGroupId == groupId) }
        } }
        sessions.withNativeReadVault(databaseId) { source, vault ->
            primary.requireCurrent(); check(MdbxOperationJournal.source(source) == primary.sourceIdentity)
            check(vault.getVaultRevision() == revision)
        }
        return PasswordDetailGroupSnapshot(listOf(primary) + loaded, loaded.size + 1 == ids.size)
    }

    suspend fun load(owner: PasswordEntry): PasswordDetailSnapshot {
        val authorize = mdbxAttachmentAuthorization()
        val request = currentCoroutineContext()
        val databaseId = requireNotNull(owner.mdbxDatabaseId)
        require(owner.keepassDatabaseId == null && owner.bitwardenVaultId == null)
        val reference = MdbxNativeReference.decode(owner.mdbxNativeRef)
        require(reference == null || reference.databaseId == databaseId)
        // Legacy logical IDs need the vault UUID; authorization is still enforced by disclosure.
        val knownId = reference?.objectId ?: owner.replicaGroupId?.takeIf {
            runCatching { UUID.fromString(it) }.isSuccess
        }
        val scope = knownId?.let { MdbxTigaScope(MdbxTigaScopeType.ENTRY, it) }
            ?: MdbxTigaScope(MdbxTigaScopeType.VAULT, null)
        return sessions.withNativeReadVault(databaseId, scope) { source, vault ->
            request.ensureActive(); authorize()
            val vaultId = vault.info().vaultId
            require(reference == null || reference.vaultId == vaultId) { "MDBX source changed" }
            val objectId = knownId ?: mdbx2PhysicalEntryId(vaultId, mdbxPasswordObjectId(owner))
            val detail = readObject(vault, objectId)
            val entry = MdbxPasswordEditorPayload.decode(detail, owner,
                Mdbx2VaultSessionExecutor.rootProjectId(vaultId), security::encryptData,
                security::decryptDataIfMonicaCiphertext).copy(
                mdbxNativeRef = MdbxNativeReference.from(source.id, vaultId, detail.summary).encode())
            PasswordDetailSnapshot(entry, MdbxPasswordEditorPayload.fields(detail, owner.id),
                authorize, MdbxOperationJournal.source(source)).also {
                request.ensureActive(); authorize()
            }
        }.also { request.ensureActive(); authorize() }
    }
}
