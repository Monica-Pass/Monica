package takagi.ru.monica.credentialexchange

import android.content.Context
import android.util.AtomicFile
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import takagi.ru.monica.repository.MdbxOperationJournal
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
    // The immutable encrypted manifest remains readable as a v1 intent. Bind progress to
    // its exact ciphertext, so replacing a manifest can never attach another run's IDs.
    @Serializable private data class Progress(val manifest: String, val passwords: List<Long>,
        val items: List<Long>, val passkeys: List<Long>)

    private fun progressFile(id: String) = AtomicFile(File(directory, "$id.progress.enc"))
    private var activeManifest: Pair<String, String>? = null

    private fun writeEncrypted(atomic: AtomicFile, value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        require(bytes.size <= MAX_BYTES)
        val stream = atomic.startWrite()
        try { stream.write(bytes); atomic.finishWrite(stream) }
        catch (error: Throwable) { atomic.failWrite(stream); throw error }
        finally { bytes.fill(0) }
    }

    private fun encrypted(atomic: AtomicFile): String {
        val bytes = atomic.openRead().use { input ->
            require(input.channel.size() <= MAX_BYTES)
            input.readBytes()
        }
        return try { String(bytes, Charsets.UTF_8) } finally { bytes.fill(0) }
    }

    fun write(intent: Intent) = synchronized(lock) {
        require(intent.passwords.size + intent.items.size + intent.passkeys.size <= 100_000)
        check(directory.isDirectory || directory.mkdirs())
        val value = security.encryptData(Json.encodeToString(intent))
        writeEncrypted(file(intent.id), value)
        activeManifest = intent.id to MdbxOperationJournal.digest(value)
        progressFile(intent.id).delete()
    }

    fun read(id: String): Intent = synchronized(lock) {
        val value = encrypted(file(id))
        val intent = Json.decodeFromString<Intent>(security.decryptData(value))
        check(intent.id == id && intent.version == 1)
        val digest = MdbxOperationJournal.digest(value)
        activeManifest = id to digest
        val progress = progressFile(id)
        if (!progress.baseFile.exists() && !File(progress.baseFile.path + ".bak").exists()) return@synchronized intent
        val saved = Json.decodeFromString<Progress>(security.decryptData(encrypted(progress)))
        check(saved.manifest == digest)
        intent.copy(committedPasswords = saved.passwords, committedItems = saved.items, committedPasskeys = saved.passkeys)
    }
    fun exists(id: String) = file(id).baseFile.exists() || File(file(id).baseFile.path + ".bak").exists()
    fun list(databaseId: Long): List<Intent> = synchronized(lock) {
        directory.listFiles().orEmpty().filter { it.name.endsWith(".json.enc") || it.name.endsWith(".json.enc.bak") }
            .map { it.name.substringBefore(".json.enc") }.distinct().also { require(it.size <= 1000) }
            .map(::read).filter { it.databaseId == databaseId }
    }
    fun acknowledge(id: String, passwords: Set<Long>, items: Set<Long>, passkeys: Set<Long>) = synchronized(lock) {
        if (activeManifest?.first != id) read(id)
        val manifest = checkNotNull(activeManifest)
        check(exists(id))
        val progress = Progress(manifest.second, passwords.toList(), items.toList(), passkeys.toList())
        writeEncrypted(progressFile(id), security.encryptData(Json.encodeToString(progress)))
    }
    fun complete(id: String) = synchronized(lock) {
        file(id).delete()
        progressFile(id).delete()
        activeManifest = null
    }

    companion object {
        private val lock = Any()
        private const val MAX_BYTES = 8 * 1024 * 1024
    }
}
