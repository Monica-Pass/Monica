package takagi.ru.monica.onepassword

import com.squareup.moshi.JsonReader
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okio.Buffer
import takagi.ru.monica.attachments.backup.PortableAttachmentBackup
import takagi.ru.monica.utils.BackupContent
import java.io.File
import java.io.InputStream
import java.net.URLConnection
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.ZipInputStream

internal object OnePasswordArchive {
    private const val MIB = 1024 * 1024
    private const val MAX_ENTRIES = 20_000
    private data class Payload(val file: File, val sha: String)

    // Entry names never become local paths. Keep payloads alive only for the restore call.
    suspend fun <T> read(
        input: InputStream,
        cache: File,
        checkActive: () -> Unit,
        consume: suspend (BackupContent) -> T,
    ): T {
        val dir = Files.createTempDirectory(cache.toPath(), "1pux-").toFile()
        try {
            val names = mutableSetOf<String>()
            val files = mutableMapOf<String, Payload>()
            val data = Buffer()
            val attributes = Buffer()
            var total = 0L
            val chunk = ByteArray(32 * 1024)
            ZipInputStream(input.buffered()).use { zip ->
                while (true) {
                    checkActive()
                    val entry = zip.nextEntry ?: break
                    val name = entry.name
                    require(name.length <= 2048 && names.add(name) && names.size <= MAX_ENTRIES)
                    val buffer = when (name) {
                        "export.data" -> data
                        "export.attributes" -> attributes
                        else -> null
                    }
                    if (name == "files/" || name == "files") {
                        require(zip.read() == -1)
                        continue
                    }
                    if (buffer == null) {
                        require(name.startsWith("files/") && name.substringAfter('/').let {
                            it.isNotBlank() && it !in setOf(".", "..") && '/' !in it && '\\' !in it
                        })
                    }
                    val limit = when (name) {
                        "export.data" -> 32 * MIB
                        "export.attributes" -> 64 * 1024
                        else -> 256 * MIB
                    }
                    val target = if (buffer == null) File(dir, names.size.toString()) else null
                    val digest = MessageDigest.getInstance("SHA-256")
                    var size = 0L
                    target?.outputStream().use { out ->
                        while (true) {
                            checkActive()
                            val n = zip.read(chunk)
                            if (n < 0) break
                            size += n
                            total += n
                            require(size <= limit && total <= 1024L * MIB)
                            if (buffer != null) buffer.write(chunk, 0, n)
                            else {
                                digest.update(chunk, 0, n)
                                requireNotNull(out).write(chunk, 0, n)
                            }
                        }
                    }
                    if (target != null) files[name] = Payload(target, digest.digest().joinToString("") { "%02x".format(it) })
                }
            }
            chunk.fill(0)
            val header = Json.parseToJsonElement(attributes.readUtf8()).jsonObject
            require(header.getValue("version").jsonPrimitive.content.toInt() == 3)
            val items = OnePasswordItems(checkActive)
            JsonReader.of(data).use { reader ->
                items.parse(reader)
                require(reader.peek() == JsonReader.Token.END_DOCUMENT)
            }
            val attachments = items.documents.map { doc ->
                checkActive()
                val prefix = "files/" + doc.id + "___"
                val path = if (prefix + doc.name in files) prefix + doc.name
                    else files.keys.single { it.startsWith(prefix) }
                val payload = files.getValue(path)
                require(doc.size == null || doc.size == payload.file.length())
                PortableAttachmentBackup.Entry(
                    parentPasswordId = doc.owner, fileName = doc.name,
                    mimeType = URLConnection.guessContentTypeFromName(doc.name) ?: "application/octet-stream",
                    sizeBytes = payload.file.length(), sha256Hex = payload.sha, payloadPath = path,
                    createdAt = doc.created, updatedAt = doc.updated,
                )
            }
            checkActive()
            return consume(items.content(PortableAttachmentBackup.RestorePlan(attachments, files.mapValues { it.value.file })))
        } finally {
            dir.deleteRecursively()
        }
    }
}
