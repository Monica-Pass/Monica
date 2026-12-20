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

    /** Runs alongside presentation of the selected content. Unknown projections remain explicit, never fabricated. */
    suspend fun group(
        primary: PasswordDetailSnapshot,
        onVerifiedMembers: ((List<PasswordDetailSnapshot>) -> Unit)? = null,
    ): PasswordDetailGroupSnapshot {
        primary.requireCurrent()
        val indexEpoch = MdbxPasswordGroupIndex.epoch()
        val groupId = primary.entry.passwordGroupId?.takeIf(String::isNotBlank)
            ?: return PasswordDetailGroupSnapshot(listOf(primary), true)
        val databaseId = requireNotNull(primary.entry.mdbxDatabaseId)
        val ref = requireNotNull(MdbxNativeReference.decode(primary.entry.mdbxNativeRef))
        val (revision, indexed) = sessions.withNativeReadVault(databaseId) { source, vault ->
            primary.requireCurrent()
            check(MdbxOperationJournal.source(source) == primary.sourceIdentity)
            ref.requireCurrent(databaseId, vault.info().vaultId, requireNotNull(vault.getObjectSummary(ref.objectId)))
            val current = vault.getVaultRevision()
            current to MdbxPasswordGroupIndex.members(source, current, groupId)
        }
        suspend fun readMembers(ids: Set<String>): PasswordDetailGroupSnapshot {
            check(ref.objectId in ids)
            val identities = if (ids.size == 1) emptyMap() else sessions.withNativeReadVault(databaseId) { source, vault ->
                primary.requireCurrent()
                check(MdbxOperationJournal.source(source) == primary.sourceIdentity)
                check(vault.getVaultRevision() == revision)
                db.mdbxPasswordProjections(databaseId, vault, revision.vaultId, ids)
            }
            val loaded = ids.filter { it != ref.objectId }.mapNotNull { id ->
                val row = identities[id] ?: return@mapNotNull null
                load(row).also {
                    check(it.sourceIdentity == primary.sourceIdentity && it.entry.passwordGroupId == groupId)
                    val member = requireNotNull(MdbxNativeReference.decode(it.entry.mdbxNativeRef))
                    check(member.vaultId == revision.vaultId && member.objectId == id)
                }
            }
            sessions.withNativeReadVault(databaseId) { source, vault ->
                primary.requireCurrent()
                check(MdbxOperationJournal.source(source) == primary.sourceIdentity)
                check(vault.getVaultRevision() == revision)
            }
            return PasswordDetailGroupSnapshot(listOf(primary) + loaded, loaded.size + 1 == ids.size)
        }
        if (indexed != null) return readMembers(indexed)

        val (summaries, priority) = sessions.withNativeReadVault(databaseId) { source, vault ->
            primary.requireCurrent()
            check(MdbxOperationJournal.source(source) == primary.sourceIdentity)
            check(vault.getVaultRevision() == revision)
            val logins = readMdbxNativeBrowser(vault).objects.values.filter { it.type == "login" }
            val candidates = if (onVerifiedMembers != null && logins.size in 33..MdbxPasswordGroupIndex.MAX_OBJECTS) {
                db.passwordEntryDao().getMdbxGroupCandidates(databaseId, primary.entry.id, groupId)
                    .mapTo(mutableSetOf()) { physicalId(vault, revision.vaultId, it) }
            } else emptySet()
            logins to candidates
        }
        if (summaries.size > MdbxPasswordGroupIndex.MAX_OBJECTS)
            return PasswordDetailGroupSnapshot(listOf(primary), false)
        val relations = ArrayList<MdbxPasswordGroupIndex.Relation>(summaries.size)
        suspend fun scan(batch: List<MdbxNativeObjectSummary>) {
            if (batch.isEmpty()) return
            val scopes = batch.map { MdbxTigaScope(MdbxTigaScopeType.ENTRY, it.id) }
            sessions.withNativeReadVault(databaseId, scopes) { source, vault ->
                check(MdbxOperationJournal.source(source) == primary.sourceIdentity)
                check(vault.getVaultRevision() == revision)
                for (summary in batch) {
                    currentCoroutineContext().ensureActive()
                    primary.requireCurrent()
                    val group = if (summary.id == ref.objectId) JsonPrimitive(groupId) else {
                        Json.parseToJsonElement(vault.readObjectPayload(summary)).jsonObject["password_group_id"]
                    }
                    relations += MdbxPasswordGroupIndex.Relation(summary.id, summary.version, group)
                }
                check(vault.getVaultRevision() == revision)
                primary.requireCurrent()
            }
        }

        // Room only orders the cold scan. Publish a bounded first batch after native disclosure,
        // identity reconciliation and a revision check. Only the full scan can populate the index.
        val pending = if (onVerifiedMembers != null && priority.isNotEmpty()) {
            val (first, rest) = summaries.partition { it.id in priority && it.id != ref.objectId }
            scan(first)
            val matches = relations.filter { it.schema == 1u && it.group == JsonPrimitive(groupId) }
            if (matches.isNotEmpty()) {
                val verified = readMembers(matches.mapTo(linkedSetOf(ref.objectId)) { it.id })
                if (verified.members.size > 1) onVerifiedMembers(verified.members)
            }
            rest
        } else summaries
        for (batch in pending.chunked(512)) {
            scan(batch)
            yield()
        }
        val members = sessions.withNativeReadVault(databaseId) { source, vault ->
            primary.requireCurrent()
            check(MdbxOperationJournal.source(source) == primary.sourceIdentity)
            check(vault.getVaultRevision() == revision)
            MdbxPasswordGroupIndex.completeRelations(source, revision, relations, indexEpoch)
            MdbxPasswordGroupIndex.members(source, revision, groupId)
        } ?: return PasswordDetailGroupSnapshot(listOf(primary), false)
        return readMembers(members)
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
            val (entry, fields) = MdbxPasswordEditorPayload.readDetail(detail, owner,
                Mdbx2VaultSessionExecutor.rootProjectId(vaultId), security::encryptData,
                security::decryptDataIfMonicaCiphertext)
            val current = entry.copy(
                mdbxNativeRef = MdbxNativeReference.from(source.id, vaultId, detail.summary).encode())
            PasswordDetailSnapshot(current, fields,
                authorize, MdbxOperationJournal.source(source)).also {
                request.ensureActive(); authorize()
            }
        }.also { request.ensureActive(); authorize() }
    }
}
