package takagi.ru.monica.credentialexchange

import android.content.Context
import android.util.AtomicFile
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import takagi.ru.monica.security.SecurityManager
import java.io.File
import java.util.UUID

/** Only a fully prepared import writes an intent. Ordinary projection refresh never resumes it. */
internal class MdbxImportResumeStore(context: Context) {
    private val directory = File(context.noBackupFilesDir, "mdbx-import-resume")
    private val security = SecurityManager(context)
    @Serializable data class Row(val kind: String, val id: Long, val objectId: String, val fingerprint: String)
    @Serializable data class Intent(val id: String, val databaseId: Long, val source: String,
        val passwords: List<Long>, val items: List<Long>, val passkeys: List<Long>,
        val committedPasswords: List<Long>, val committedItems: List<Long>, val committedPasskeys: List<Long>,
        val touchedPasswords: List<Long>, val touchedItems: List<Long>, val rows: List<Row>, val version: Int = 1)

    private fun file(id: String): AtomicFile {
        UUID.fromString(id)
        return AtomicFile(File(directory, "$id.json.enc"))
    }
    fun write(intent: Intent) = synchronized(lock) {
        require(intent.passwords.size + intent.items.size + intent.passkeys.size <= 100_000)
        check(directory.isDirectory || directory.mkdirs())
        val bytes = security.encryptData(Json.encodeToString(intent)).toByteArray(Charsets.UTF_8)
        require(bytes.size <= MAX_BYTES)
        val atomic = file(intent.id); val stream = atomic.startWrite()
        try { stream.write(bytes); atomic.finishWrite(stream) }
        catch (error: Throwable) { atomic.failWrite(stream); throw error }
        finally { bytes.fill(0) }
    }
    fun read(id: String): Intent {
        val bytes = file(id).openRead().use { input ->
            require(input.channel.size() <= MAX_BYTES); input.readBytes()
        }
        try {
            return Json.decodeFromString<Intent>(security.decryptData(String(bytes, Charsets.UTF_8))).also {
                check(it.id == id && it.version == 1)
            }
        } finally { bytes.fill(0) }
    }
    fun exists(id: String) = file(id).baseFile.exists() || File(file(id).baseFile.path + ".bak").exists()
    fun list(databaseId: Long): List<Intent> = synchronized(lock) {
        directory.listFiles().orEmpty().filter { it.name.endsWith(".json.enc") || it.name.endsWith(".json.enc.bak") }
            .map { it.name.substringBefore(".json.enc") }.distinct().also { require(it.size <= 1000) }
            .map(::read).filter { it.databaseId == databaseId }
    }
    fun acknowledge(id: String, passwords: Set<Long>, items: Set<Long>, passkeys: Set<Long>) = synchronized(lock) {
        val intent = read(id)
        write(intent.copy(committedPasswords = passwords.toList(), committedItems = items.toList(), committedPasskeys = passkeys.toList()))
    }
    fun complete(id: String) = synchronized(lock) { file(id).delete() }

    companion object {
        private val lock = Any()
        private const val MAX_BYTES = 8 * 1024 * 1024
    }
}
