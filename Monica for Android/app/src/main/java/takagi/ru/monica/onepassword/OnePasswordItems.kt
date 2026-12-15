package takagi.ru.monica.onepassword

import com.squareup.moshi.JsonReader
import kotlinx.serialization.json.*
import takagi.ru.monica.attachments.backup.PortableAttachmentBackup
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.utils.BackupContent
import takagi.ru.monica.utils.CustomFieldBackupEntry
import takagi.ru.monica.utils.PasswordHistoryBackupEntry
import takagi.ru.monica.utils.PasswordWebsiteCodec
import java.util.Date

internal class OnePasswordItems(private val checkActive: () -> Unit) {
    data class Document(val owner: Long, val id: String, val name: String, val size: Long?, val created: Long, val updated: Long)

    val documents = mutableListOf<Document>()
    private val entries = mutableListOf<PasswordEntry>()
    private val fields = mutableMapOf<Long, MutableList<CustomFieldBackupEntry>>()
    private val history = mutableListOf<PasswordHistoryBackupEntry>()
    private var fieldCount = 0

    fun content(plan: PortableAttachmentBackup.RestorePlan) = BackupContent(
        entries, emptyList(), customFieldsMap = fields, passwordHistory = history, portableAttachments = plan,
    )

    fun parse(reader: JsonReader) {
        reader.container("accounts") {
            container("vaults") {
                container("items") {
                    checkActive()
                    require(entries.size < 50_000)
                    add(readObject())
                }
            }
        }
        require(entries.isNotEmpty())
    }

    // An attrs object can appear after its children. Attach it to this range only.
    private fun JsonReader.container(key: String, child: JsonReader.() -> Unit) {
        val first = entries.size
        var attrs: JsonObject? = null
        var found = false
        beginObject()
        while (hasNext()) {
            when (nextName()) {
                "attrs" -> attrs = readObject()
                key -> {
                    require(!found)
                    found = true
                    beginArray()
                    while (hasNext()) child()
                    endArray()
                }
                else -> skipValue()
            }
        }
        endObject()
        require(found)
        attrs?.let { source ->
            val label = if (key == "items") "vault" else "account"
            val name = source.text("name").ifBlank { source.text("accountName") }
            val value = listOf(name, source.text("uuid")).filter(String::isNotBlank).joinToString(" · ")
            if (value.isNotEmpty()) for (i in first until entries.size) {
                fields.getValue(entries[i].id) += CustomFieldBackupEntry("1Password · $label", value, true)
            }
        }
    }

    private fun JsonReader.readObject(): JsonObject = nextSource().use { source ->
        require(!source.request(1024 * 1024L))
        Json.parseToJsonElement(source.readUtf8()).jsonObject
    }

    private fun JsonObject.text(name: String): String = this[name]?.jsonPrimitive?.contentOrNull.orEmpty()
    private fun JsonObject.objects(name: String) = this[name]?.takeUnless { it is JsonNull }?.jsonArray.orEmpty().map { it.jsonObject }
    private fun JsonObject.millis(name: String, default: Long) =
        text(name).takeIf(String::isNotEmpty)?.let { Math.multiplyExact(it.toLong(), 1000L) } ?: default

    private fun add(item: JsonObject) {
        val owner = entries.size + 1L
        val details = item.getValue("details").jsonObject
        val overview = item.getValue("overview").jsonObject
        val created = item.millis("createdAt", 0)
        val updated = item.millis("updatedAt", created)
        val archived = item.text("state") == "archived"
        val uuid = item.text("uuid")
        require(uuid.isNotBlank())
        val extra = mutableListOf<CustomFieldBackupEntry>()
        fields[owner] = extra
        fun field(title: String, value: String, hidden: Boolean) {
            require(++fieldCount <= 200_000)
            extra += CustomFieldBackupEntry(title, value, hidden)
        }
        fun document(data: JsonObject) {
            val id = data.text("documentId")
            val name = data.text("fileName")
            require(id.isNotBlank() && '/' !in id && '\\' !in id && "___" !in id)
            require(name.isNotBlank() && '/' !in name && '\\' !in name && name !in setOf(".", "..") && '\u0000' !in name)
            val size = data.text("decryptedSize").takeIf(String::isNotBlank)?.toLong()
            documents += Document(owner, id, name, size, created, updated)
        }
        val urls = mutableListOf(overview.text("url"))
        urls += overview.objects("urls").map { it.text("url") }
        var username: String? = null
        var password: String? = null
        var otp = ""
        for (login in details.objects("loginFields")) {
            val value = login.text("value")
            when {
                login.text("designation") == "username" && username == null -> username = value
                login.text("designation") == "password" && password == null -> password = value
                else -> field(login.text("name").ifBlank { login.text("id").ifBlank { "1Password" } }, value, true)
            }
        }
        details["documentAttributes"]?.takeUnless { it is JsonNull }?.let { document(it.jsonObject) }
        for (section in details.objects("sections")) {
            for (f in section.objects("fields")) {
                val title = f.text("title").ifBlank { f.text("id").ifBlank { "1Password" } }
                val label = listOf(section.text("title"), title).filter(String::isNotBlank).joinToString(" · ")
                val raw = f.getValue("value")
                val pair = (raw as? JsonObject)?.entries?.singleOrNull()
                val type = pair?.key
                val value = pair?.value ?: raw
                if (type == "file" || type == "document") {
                    document(value.jsonObject)
                    field(label, value.jsonObject.text("fileName"), f.text("guarded") == "true")
                    continue
                }
                val text = when {
                    value is JsonPrimitive -> value.contentOrNull.orEmpty()
                    type == "email" && value is JsonObject -> value.text("email_address").ifBlank { value.toString() }
                    else -> value.toString()
                }
                if (type == "totp" && otp.isEmpty()) otp = text
                val hidden = f.text("guarded") == "true" || type !in visibleTypes
                field(label, text, hidden)
                if (!hidden && type == "url") urls += text
            }
        }
        for (past in details.objects("passwordHistory")) {
            history += PasswordHistoryBackupEntry(owner, past.getValue("value").jsonPrimitive.content, past.millis("time", updated))
        }
        // Preserve template-specific attributes and field metadata without duplicating login passwords.
        val metadata = buildJsonObject {
            item.forEach { (k,v) -> if (k != "details" && k != "overview") put(k,v) }
            put("overview", JsonObject(overview - setOf("title", "url")))
            put("details", JsonObject(details - setOf("loginFields", "notesPlain", "passwordHistory", "sections")))
            put("sections", JsonArray(details.objects("sections").map { section ->
                JsonObject(section + ("fields" to JsonArray(section.objects("fields").map { f ->
                    val value = f.getValue("value")
                    val type = (value as? JsonObject)?.keys?.singleOrNull()
                    if (type == null || value.jsonObject[type] !is JsonPrimitive) f
                    else JsonObject((f - "value") + ("type" to JsonPrimitive(type)))
                })))
            }))
        }
        field("1Password · 1PUX", metadata.toString(), true)
        entries += PasswordEntry(
            id = owner, title = overview.text("title").ifBlank { uuid },
            website = PasswordWebsiteCodec.encode(urls), username = username.orEmpty(),
            password = password ?: details.text("password"), notes = details.text("notesPlain"),
            createdAt = Date(created), updatedAt = Date(updated),
            isFavorite = (item.text("favIndex").toLongOrNull() ?: 0) > 0,
            isArchived = archived, archivedAt = if (archived) Date(updated) else null,
            authenticatorKey = otp,
        )
    }

    private companion object {
        val visibleTypes = setOf("string", "email", "phone", "url", "date", "monthYear", "menu", "gender", "address", "reference")
    }
}
