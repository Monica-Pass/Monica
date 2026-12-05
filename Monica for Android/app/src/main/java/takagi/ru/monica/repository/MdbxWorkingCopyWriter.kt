package takagi.ru.monica.repository

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import takagi.ru.monica.security.SecurityManager
import uniffi.mdbx_ffi.MdbxVault
import java.io.File
import java.io.RandomAccessFile
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** A device sequence belongs to one working-copy lineage, never to all copies on an installation. */
internal class MdbxWorkingCopyWriter(context: Context, private val security: SecurityManager) {
    private val directory = File(context.noBackupFilesDir, "mdbx-working-writers")
    @Serializable private data class State(val actor: String, val anchor: String? = null,
        val uncertain: Boolean = false, val version: Int = 1)
    private fun key(file: File) = MdbxOperationJournal.digest(file.canonicalPath)
    private fun stateFile(file: File) = AtomicFile(File(directory, key(file) + ".json.enc"))
    private fun read(file: File): State? {
        val atomic = stateFile(file)
        if (!atomic.baseFile.exists() && !File(atomic.baseFile.path + ".bak").exists()) return null
        return atomic.openRead().use { input ->
            require(input.channel.size() <= 4096)
            Json.decodeFromString<State>(security.decryptData(input.readBytes().toString(Charsets.UTF_8)))
                .also { require(it.version == 1) }
        }
    }
    private fun write(file: File, state: State) {
        check(directory.isDirectory || directory.mkdirs())
        val atomic = stateFile(file); val stream = atomic.startWrite()
        try {
            stream.write(security.encryptData(Json.encodeToString(state)).toByteArray())
            atomic.finishWrite(stream)
        } catch (error: Throwable) { atomic.failWrite(stream); throw error }
    }
    suspend fun <T> withLock(file: File, block: suspend () -> T): T = withContext(Dispatchers.IO) {
        check(directory.isDirectory || directory.mkdirs())
        val path = File(directory, key(file) + ".lock").canonicalPath
        locks.getOrPut(path) { Mutex() }.withLock {
            RandomAccessFile(path, "rw").use { handle -> handle.channel.lock().use { block() } }
        }
    }
    // Called under the working-file lease. A crash before recording the resulting head
    // rotates the actor on reopen, even if native committed just before process death.
    fun open(file: File, open: (String) -> MdbxVault): MdbxVault {
        var state = read(file)
        if (state == null || state.uncertain) {
            state = State("monica-copy-${UUID.randomUUID()}"); write(file, state)
        }
        var vault = open(state.actor)
        try {
            if (state.anchor != null && vault.getCommitHistory(state.anchor) == null) {
                vault.close()
                state = State("monica-copy-${UUID.randomUUID()}"); write(file, state)
                vault = open(state.actor)
            }
            return vault
        } catch (error: Throwable) { vault.close(); throw error }
    }
    fun begin(file: File, vault: MdbxVault) {
        val state = checkNotNull(read(file))
        check(state.actor == vault.info().deviceId && !state.uncertain)
        write(file, state.copy(uncertain = true))
    }
    fun finish(file: File, vault: MdbxVault) {
        val state = checkNotNull(read(file))
        check(state.actor == vault.info().deviceId)
        val head = vault.getVaultRevision().branches.firstOrNull { it.branchName == "main" }?.headCommitId
        write(file, state.copy(anchor = head, uncertain = false))
    }
    companion object { private val locks = ConcurrentHashMap<String, Mutex>() }
}
