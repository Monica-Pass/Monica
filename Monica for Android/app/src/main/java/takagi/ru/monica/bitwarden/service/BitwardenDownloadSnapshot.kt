package takagi.ru.monica.bitwarden.service

import kotlinx.serialization.json.*
import takagi.ru.monica.bitwarden.api.FolderApiResponse
import takagi.ru.monica.bitwarden.api.SendApiResponse
import takagi.ru.monica.bitwarden.api.SyncResponse

/** Only a complete list of unique wire IDs can be used to infer that a local row disappeared. */
internal class BitwardenDownloadSnapshot private constructor(
    val response: SyncResponse,
    val cipherIds: Set<String>,
    val restrictedCipherIds: Set<String>,
    val folderIds: Set<String>?,
    val sendIds: Set<String>?,
    val unreadable: List<Pair<SyncIssueKind, String>>,
) {
    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun decode(source: JsonObject): BitwardenDownloadSnapshot {
            val envelope = BitwardenCipherDocument.syncEnvelope(source)
            val header = json.decodeFromJsonElement<SyncResponse>(JsonObject(envelope - setOf("ciphers", "folders", "sends")))
            val unreadable = mutableListOf<Pair<SyncIssueKind, String>>()
            val restricted = mutableSetOf<String>()

            fun <T> rows(name: String, kind: SyncIssueKind, decode: (JsonObject) -> T): Pair<List<T>, Set<String>>? {
                val section = envelope[name]
                if (section == null || section == JsonNull) return null
                require(section is JsonArray) { "Invalid sync list" }
                val ids = mutableSetOf<String>()
                val values = section.mapNotNull { raw ->
                    val row = raw as? JsonObject ?: error("Missing sync identity")
                    val id = (row.uniqueField("id") as? JsonPrimitive)?.takeIf { it.isString }?.content
                    require(!id.isNullOrBlank() && ids.add(id)) { "Missing or duplicate sync identity" }
                    // Respect a visibility withdrawal even when the payload itself cannot be decoded.
                    if (kind == SyncIssueKind.CIPHER) {
                        val org = row.uniqueField("organizationId")
                        val view = row.uniqueField("viewPassword")
                        require(org == null || org == JsonNull || org is JsonPrimitive && org.isString) { "Invalid sync ownership" }
                        require(view == null || view == JsonNull || view is JsonPrimitive && !view.isString && view.booleanOrNull != null) { "Invalid sync visibility" }
                        if (org is JsonPrimitive && !org.contentOrNull.isNullOrBlank() && view == JsonPrimitive(false)) restricted += id
                    }
                    try {
                        decode(row)
                    } catch (_: IllegalArgumentException) {
                        unreadable += kind to id
                        null
                    } catch (_: IllegalStateException) {
                        unreadable += kind to id
                        null
                    }
                }
                return values to ids
            }

            val ciphers = rows("ciphers", SyncIssueKind.CIPHER, BitwardenCipherDocument::decode) ?: error("Missing cipher list")
            val folders = rows("folders", SyncIssueKind.FOLDER) { row ->
                json.decodeFromJsonElement<FolderApiResponse>(row).also {
                    require(it.id.isNotBlank() && !it.name.isNullOrBlank()) { "Incomplete folder" }
                }
            }
            val sends = rows("sends", SyncIssueKind.SEND) { row ->
                require((row.uniqueField("type") as? JsonPrimitive)?.intOrNull != null) { "Incomplete Send" }
                json.decodeFromJsonElement<SendApiResponse>(row).also { require(it.id.isNotBlank()) { "Incomplete Send" } }
            }
            return BitwardenDownloadSnapshot(header.copy(ciphers = ciphers.first, folders = folders?.first.orEmpty(), sends = sends?.first),
                ciphers.second, restricted, folders?.second, sends?.second, unreadable)
        }

        private fun JsonObject.uniqueField(name: String): JsonElement? {
            var match: JsonElement? = null
            for ((key, value) in entries) {
                if (!key.equals(name, ignoreCase = true)) continue
                require(match == null) { "Ambiguous sync field" }
                match = value
            }
            return match
        }
    }
}
