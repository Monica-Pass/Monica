package takagi.ru.monica.repository

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import uniffi.mdbx_ffi.MdbxObjectSummary

/** Non-secret revision metadata. An absent legacy reference never grants write authority. */
@Serializable
internal data class MdbxNativeReference(
    val databaseId: Long,
    val vaultId: String,
    val objectId: String,
    val collectionId: String,
    val type: String,
    val schema: Int,
    val revision: String,
    val processSession: String = "",
    val dataGeneration: Long = -1,
    val lockGeneration: Long = -1,
    val foregroundGeneration: Long = -1,
) {
    fun encode(): String = Json.encodeToString(this)
    fun sameRevision(other: MdbxNativeReference): Boolean = databaseId == other.databaseId && vaultId == other.vaultId &&
        objectId == other.objectId && collectionId == other.collectionId && type == other.type && schema == other.schema && revision == other.revision
    fun requireCurrent(databaseId: Long, vaultId: String, summary: MdbxObjectSummary) {
        check(this == from(databaseId, vaultId, summary)) { "MDBX entry changed; reopen the editor" }
        require(schema == 1) { "This MDBX object schema is read-only" }
    }

    companion object {
        private val processSession = java.util.UUID.randomUUID().toString()
        fun decode(value: String?): MdbxNativeReference? = value?.let { Json.decodeFromString<MdbxNativeReference>(it) }
        fun from(databaseId: Long, vaultId: String, summary: MdbxObjectSummary) = MdbxNativeReference(
            databaseId, vaultId, summary.objectId, summary.collectionId, summary.objectTypeId,
            summary.payloadSchemaVersion.toInt(), summary.headCommitId, processSession,
            takagi.ru.monica.security.SecurityManager.dataReadGeneration.value,
            takagi.ru.monica.security.SessionManager.lockGeneration.value,
            Mdbx2NativeReadSessions.foregroundGeneration,
        )
        fun from(databaseId: Long, vaultId: String, summary: MdbxNativeObjectSummary) = MdbxNativeReference(
            databaseId, vaultId, summary.id, summary.collectionId, summary.type,
            summary.version.toInt(), summary.revision, processSession,
            takagi.ru.monica.security.SecurityManager.dataReadGeneration.value,
            takagi.ru.monica.security.SessionManager.lockGeneration.value,
            Mdbx2NativeReadSessions.foregroundGeneration,
        )
    }
}
