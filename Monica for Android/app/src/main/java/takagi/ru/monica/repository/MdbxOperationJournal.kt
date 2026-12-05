package takagi.ru.monica.repository

import android.content.Context
import android.util.AtomicFile
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import takagi.ru.monica.data.LocalMdbxDatabase
import takagi.ru.monica.data.resolvedActiveFilePath
import takagi.ru.monica.security.SecurityManager
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest
import java.util.UUID
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Encrypted recovery metadata, persisted before entering the native transaction. No vault copy. */
internal class MdbxOperationJournal(context: Context, private val security: SecurityManager, kind: String = "secure") {
    init { require(kind in setOf("secure", "passkey", "password", "attachment", "manager", "native-editor", "token", "steam", "import", "import-resume", "manager-batch", "manager-delete", "manager-move", "device-sync", "folder", "manager-tree", "external-publish", "passkey-transfer")) }
    private val directory = File(context.noBackupFilesDir, "mdbx-operation-journal/$kind")
    @Serializable data class Target(val kind: String, val roomId: Long, val objectId: String)
    @Serializable data class Pending(val source: String, val vaultId: String, val requestHash: String,
        val operationId: String, val targets: List<Target>, val revisionHash: String,
        val commandsHash: String, val version: Int = 1, val nativeStarted: Boolean = true,
        val verifiedTargets: Map<String, String> = emptyMap(), val tree: MdbxTreeIntent? = null)

    private fun file(databaseId: Long) = AtomicFile(File(directory, "$databaseId.json.enc"))
    suspend fun <T> withLock(databaseId: Long, block: suspend () -> T): T = withContext(Dispatchers.IO) {
        check(directory.isDirectory || directory.mkdirs())
        val path = File(directory, "$databaseId.lock").canonicalPath
        locks.getOrPut(path) { Mutex() }.withLock {
            RandomAccessFile(path, "rw").use { handle ->
                handle.channel.lock().use { block() }
            }
        }
    }
    fun read(databaseId: Long): Pending? {
        val atomic = file(databaseId)
        if (!atomic.baseFile.exists() && !File(atomic.baseFile.path + ".bak").exists()) return null
        val bytes = atomic.openRead().use { input ->
            require(input.channel.size() <= 256 * 1024) { "MDBX recovery journal exceeds its limit" }
            input.readBytes()
        }
        return try {
            Json.decodeFromString<Pending>(security.decryptData(String(bytes, Charsets.UTF_8))).also {
                require(it.version == 1 && it.targets.size <= 512)
                UUID.fromString(it.operationId)
            }
        } finally { bytes.fill(0) }
    }
    fun write(databaseId: Long, pending: Pending) {
        require(pending.targets.size <= 512)
        check(directory.isDirectory || directory.mkdirs())
        val bytes = security.encryptData(Json.encodeToString(pending)).toByteArray(Charsets.UTF_8)
        require(bytes.size <= 256 * 1024)
        val atomic = file(databaseId)
        val stream = atomic.startWrite()
        try { stream.write(bytes); atomic.finishWrite(stream) }
        catch (failure: Throwable) { atomic.failWrite(stream); throw failure }
        finally { bytes.fill(0) }
    }
    /** Legacy journals default to entered/unknown. Only an explicit durable pre-native
     * marker, under the same source and journal lock, may be abandoned automatically. */
    fun readForWrite(databaseId: Long): Pending? {
        val pending = read(databaseId) ?: return null
        val lease = MdbxSourceLease.active() ?: return pending
        if (!pending.nativeStarted) {
            lease.verifyUnentered(pending)
            complete(databaseId, pending.operationId)
            return null
        }
        return pending
    }
    fun writePrepared(databaseId: Long, pending: Pending) = write(databaseId, pending.copy(nativeStarted = false))
    fun markEntered(databaseId: Long, operationId: String) {
        val durable = checkNotNull(read(databaseId))
        check(durable.operationId == operationId)
        MdbxSourceLease.active()?.verifyPending(durable)
        if (!durable.nativeStarted) write(databaseId, durable.copy(nativeStarted = true))
    }
    fun complete(databaseId: Long, operationId: String) {
        val pending = checkNotNull(read(databaseId))
        check(pending.operationId == operationId)
        MdbxSourceLease.active()?.verifyPending(pending)
        file(databaseId).delete()
    }

    /** Finish transport recovery first, then read the merged native result and acknowledge its source. */
    suspend fun <T> finish(sessions: Mdbx2VaultSessionExecutor, databaseId: Long, operationId: String,
        authorize: () -> Unit,
        project: suspend (LocalMdbxDatabase, uniffi.mdbx_ffi.MdbxVault, Pending) -> T): T =
        sessions.withReceiptVault(databaseId) { source, vault ->
            authorize()
            val pending = checkNotNull(read(databaseId))
            check(pending.operationId == operationId)
            check(pending.source == source(source) && pending.vaultId == vault.info().vaultId)
            check(vault.getOperationReceipt(operationId)?.item?.operationId == operationId) { "MDBX receipt missing; recovery retained" }
            project(source, vault, pending).also { authorize(); complete(databaseId, operationId) }
        }
    /** Only a rejection before mutation permits dropping the recovery intent. */
    fun <T> commit(databaseId: Long, pending: Pending, newlyPrepared: Boolean,
        authorize: () -> Unit, write: () -> T): T {
        try { authorize() }
        catch (failure: Throwable) {
            // This invocation has not entered native code. An older unresolved intent
            // still belongs to its earlier invocation and must remain recoverable.
            if (newlyPrepared) complete(databaseId, pending.operationId)
            throw failure
        }
        // Persist the uncertain boundary before any FFI call. A crash afterwards
        // must retain the intent even when no receipt can currently be found.
        markEntered(databaseId, pending.operationId)
        return try { write() }
        catch (rejected: MdbxNativeWriteNotApplied) {
            // The SDK proves rejection/rollback of this invocation and checks
            // there is no committed receipt in this opened source. Callers have
            // already verified source identity and any earlier intent/baseline.
            complete(databaseId, pending.operationId)
            throw rejected
        }
        catch (conflict: uniffi.mdbx_ffi.MdbxFfiException.RevisionConflict) {
            // The public guarded operation checks this before applying any command.
            // All other native failures retain the journal until a receipt is verified.
            complete(databaseId, pending.operationId)
            throw conflict
        }
    }
    companion object {
        private val locks = ConcurrentHashMap<String, Mutex>()
        fun digest(value: String): String = MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
        fun source(database: LocalMdbxDatabase): String {
            val path = File(database.resolvedActiveFilePath()).canonicalFile
            val identity = checkNotNull(Files.readAttributes(path.toPath(), BasicFileAttributes::class.java).fileKey())
            // Length-delimited serialization prevents separator collisions. Timestamps and WAL
            // sizes change during a legitimate commit; file identity and source configuration do not.
            return digest(Json.encodeToString(listOf(database.id.toString(), path.path, identity.toString(),
                database.engineType, database.sourceType, database.sourceId?.toString(), database.filePath,
                database.workingCopyPath, database.externalTreeUri, database.encryptedPassword,
                database.unlockMethod, database.keyFileUri, database.keyFileFingerprint)))
        }
    }
}
