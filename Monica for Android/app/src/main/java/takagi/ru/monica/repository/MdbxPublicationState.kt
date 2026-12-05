package takagi.ru.monica.repository

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.asContextElement
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import takagi.ru.monica.data.LocalMdbxDatabase
import takagi.ru.monica.security.SecurityManager
import uniffi.mdbx_ffi.MdbxIncrementalSyncCheckpoint
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap

internal object MdbxPublicationBoundary {
    enum class Mode { REQUIRED, LOCAL_COMMIT, TRANSPORT }
    private val current = ThreadLocal<Mode?>()
    val mode get() = current.get() ?: Mode.REQUIRED
    suspend fun <T> local(block: suspend () -> T): T = withContext(current.asContextElement(Mode.LOCAL_COMMIT)) { block() }
    suspend fun <T> transport(block: suspend () -> T): T = withContext(current.asContextElement(Mode.TRANSPORT)) { block() }
}

/** Confirmation is target/source-bound. Missing scheduling or Room state is reconstructed from native inventory. */
internal class MdbxPublicationState(context: Context, private val security: SecurityManager) {
    private val directory = File(context.noBackupFilesDir, "mdbx-publication-v1")
    @Serializable data class Checkpoint(val commits: String, val deltas: String) {
        constructor(value: MdbxIncrementalSyncCheckpoint) : this(value.commitInventory, value.deltaInventory)
        fun native() = MdbxIncrementalSyncCheckpoint(commits, deltas)
    }
    @Serializable data class Material(val relative: String, val bytes: Long, val sha256: String)
    @Serializable data class Batch(val id: String, val checkpoint: Checkpoint,
        val files: List<Material>, val phase: String = "prepared", val published: Checkpoint? = null,
        val previousTarget: String? = null, val upload: Material? = null)
    @Serializable data class State(val source: String, val vaultId: String,
        val confirmed: Checkpoint? = null, val batch: Batch? = null, val version: Int = 1)

    fun directory(source: LocalMdbxDatabase): File = File(directory, "${source.id}/${MdbxOperationJournal.source(source)}")
    private fun atomic(source: LocalMdbxDatabase) = AtomicFile(File(directory(source), "state.json.enc"))
    private fun readUnlocked(source: LocalMdbxDatabase): State? {
        val atomic = atomic(source)
        if (!atomic.baseFile.exists() && !File(atomic.baseFile.path + ".bak").exists()) return null
        return atomic.openRead().use { input ->
            require(input.channel.size() <= 512 * 1024)
            Json.decodeFromString<State>(security.decryptData(input.readBytes().toString(Charsets.UTF_8)))
                .also { require(it.version == 1 && it.source == MdbxOperationJournal.source(source)) }
        }
    }
    private fun writeUnlocked(source: LocalMdbxDatabase, value: State) {
        require(value.source == MdbxOperationJournal.source(source) && value.version == 1)
        check(directory(source).isDirectory || directory(source).mkdirs())
        val bytes = security.encryptData(Json.encodeToString(value)).toByteArray()
        require(bytes.size <= 512 * 1024)
        val atomic = atomic(source); val output = atomic.startWrite()
        try { output.write(bytes); atomic.finishWrite(output) }
        catch (error: Throwable) { atomic.failWrite(output); throw error }
        finally { bytes.fill(0) }
    }
    private fun <T> locked(source: LocalMdbxDatabase, block: () -> T): T {
        val directory = directory(source)
        check(directory.isDirectory || directory.mkdirs())
        val path = File(directory, "state.lock").canonicalPath
        return synchronized(locks.getOrPut(path) { Any() }) {
            RandomAccessFile(path, "rw").use { handle -> handle.channel.lock().use { block() } }
        }
    }
    fun read(source: LocalMdbxDatabase): State? = locked(source) { readUnlocked(source) }
    fun write(source: LocalMdbxDatabase, value: State) = locked(source) { writeUnlocked(source, value) }
    fun ensure(source: LocalMdbxDatabase, vaultId: String): State = locked(source) {
        (readUnlocked(source) ?: State(MdbxOperationJournal.source(source), vaultId).also { writeUnlocked(source, it) })
            .also { check(it.vaultId == vaultId) { "Publication belongs to another vault; recovery retained" } }
    }
    fun confirm(source: LocalMdbxDatabase, vaultId: String, checkpoint: MdbxIncrementalSyncCheckpoint) = locked(source) {
        val state = readUnlocked(source) ?: State(MdbxOperationJournal.source(source), vaultId)
        check(state.vaultId == vaultId)
        writeUnlocked(source, state.copy(confirmed = Checkpoint(checkpoint)))
    }
    companion object { private val locks = ConcurrentHashMap<String, Any>() }
}
