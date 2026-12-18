package takagi.ru.monica.repository

import kotlinx.serialization.json.*
import takagi.ru.monica.data.LocalMdbxDatabase
import takagi.ru.monica.security.SecurityManager
import uniffi.mdbx_ffi.MdbxVaultRevision

/** Bounded, revocable relationship metadata. Never stores payloads or grants write permission. */
internal object MdbxPasswordGroupIndex {
    const val MAX_OBJECTS = 20_000
    data class Epoch(val data: Long, val foreground: Long, val lock: Long)
    fun epoch() = Epoch(SecurityManager.dataReadGeneration.value, Mdbx2NativeReadSessions.foregroundGeneration,
        takagi.ru.monica.security.SessionManager.lockGeneration.value)
    private data class Key(val source: String, val vault: String, val heads: Map<String, String>, val generation: Long,
        val foreground: Long, val lock: Long)
    private data class Index(val key: Key, val groups: Map<String, Set<String>>)
    private val indexes = LinkedHashMap<Long, Index>()
    init { Mdbx2NativeReadSessions.onRevoke { synchronized(indexes) { indexes.clear() } } }

    private fun key(source: LocalMdbxDatabase, revision: MdbxVaultRevision) = Key(
        MdbxOperationJournal.source(source), revision.vaultId,
        revision.branches.associate { it.branchId to it.headCommitId }, SecurityManager.dataReadGeneration.value,
        Mdbx2NativeReadSessions.foregroundGeneration, takagi.ru.monica.security.SessionManager.lockGeneration.value)

    fun members(source: LocalMdbxDatabase, revision: MdbxVaultRevision, group: String): Set<String>? =
        synchronized(indexes) { indexes[source.id]?.takeIf { it.key == key(source, revision) }?.let { it.groups[group].orEmpty() } }

    /** Caller proves the enumeration and revision are complete. Unknown login schemas prevent reuse. */
    fun complete(source: LocalMdbxDatabase, revision: MdbxVaultRevision, objects: List<Triple<String, UInt, String>>, started: Epoch) {
        if (objects.size > MAX_OBJECTS) return
        val relations = objects.map { (id, schema, payload) ->
            val parsed = runCatching { Json.parseToJsonElement(payload).jsonObject }.getOrNull() ?: return
            Relation(id, schema, parsed["password_group_id"])
        }
        completeRelations(source, revision, relations, started)
    }

    data class Relation(val id: String, val schema: UInt, val group: JsonElement?)

    fun completeRelations(source: LocalMdbxDatabase, revision: MdbxVaultRevision, relations: List<Relation>, started: Epoch) {
        if (relations.size > MAX_OBJECTS) return
        val groups = LinkedHashMap<String, MutableSet<String>>()
        for ((id, schema, group) in relations) {
            if (schema != 1u) return
            if (group == null || group == JsonNull) continue
            if (group !is JsonPrimitive || !group.isString) return
            if (group.content.isNotBlank()) groups.getOrPut(group.content) { linkedSetOf() }.add(id)
        }
        synchronized(indexes) {
            if (started != epoch() || !Mdbx2NativeReadSessions.isForeground || !takagi.ru.monica.security.SessionManager.isUnlocked.value) return
            indexes[source.id] = Index(key(source, revision), groups.mapValues { it.value.toSet() })
            while (indexes.size > 4) indexes.remove(indexes.keys.first())
        }
    }
}
