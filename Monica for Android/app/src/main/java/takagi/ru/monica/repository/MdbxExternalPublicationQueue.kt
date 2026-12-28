package takagi.ru.monica.repository

import android.content.Context
import android.os.SystemClock.elapsedRealtime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import takagi.ru.monica.data.*
import takagi.ru.monica.mdbx.MdbxDiagLogger
import takagi.ru.monica.security.SecurityManager
import java.io.File
import java.security.MessageDigest
import java.util.UUID

/** Local durability is independent of job scheduling. Every retry binds native state to one target. */
internal class MdbxExternalPublicationQueue(context: Context, private val dao: LocalMdbxDatabaseDao,
    private val security: SecurityManager) {
    private val app = context.applicationContext
    private val states = MdbxPublicationState(app, security)
    private val sessions = Mdbx2VaultSessionExecutor(app, dao, security)
    private val storage = Mdbx2ExternalStorage(app)
    private val locks = MdbxOperationJournal(app, security, "external-publish")

    suspend fun <T> withRequiredWrite(id: Long, block: suspend () -> T): T = locks.withLock(id) {
        val row = checkNotNull(dao.getDatabaseById(id))
        if (states.read(row)?.batch != null) flushLocked(id) {}
        block()
    }

    suspend fun flush(id: Long, afterStage: suspend (String) -> Unit = {}): Boolean = withContext(Dispatchers.IO) {
        locks.withLock(id) { flushLocked(id, afterStage = afterStage) }
    }

    // A recovered batch or an edit during provider I/O can leave a newer revision pending.
    // Keep the original session and source for each pass, including WorkManager retries.
    suspend fun drain(
        database: LocalMdbxDatabase,
        authorize: () -> Unit = mdbxAttachmentAuthorization()
    ): Boolean = timedPublication("drain") { stage ->
        authorize()
        val expected = MdbxOperationJournal.source(database)
        locks.withLock(database.id) {
            stage("locked")
            repeat(3) {
                if (flushLocked(database.id, expected, authorize, afterStage = stage)) return@withLock true
            }
            false
        }
    }

    // Keep provider I/O off the live vault's write lease, even on the first page refresh.
    suspend fun refresh(
        database: LocalMdbxDatabase,
        authorize: () -> Unit,
        updateProjection: suspend () -> Unit = {}
    ): Boolean = timedPublication("refresh") { stage ->
        val id = database.id
        val expected = MdbxOperationJournal.source(database)
        val complete = locks.withLock(id) {
            stage("locked")
            authorize()
            // A recovered upload may predate an independent edit to the external document.
            val initial = states.read(database)
            val current = if (initial?.batch != null) {
                flushLocked(id, expected, authorize, afterStage = stage)
                states.read(database)
            } else initial
            // Check the document outside the native lease. Saves during this read will be
            // included in the snapshot, and publication still rechecks the target under lock.
            val observed = if (current?.confirmed != null && current.batch == null) {
                check(MdbxOperationJournal.source(checkNotNull(dao.getDatabaseById(id))) == expected)
                authorize()
                storage.fingerprintUri(android.net.Uri.parse(database.filePath))
            } else null
            stage("checked")
            val published = flushLocked(id, expected, authorize, refresh = true, observed = observed, afterStage = stage)
            // A save can land while the provider is processing the frozen snapshot.
            published || flushLocked(id, expected, authorize, afterStage = stage)
        }
        // The list may take longer to update than the transfer. Let other writers and the
        // worker run meanwhile, then settle any late save under the original authorization.
        authorize()
        stage("projection-start")
        updateProjection()
        stage("projected")
        authorize()
        val current = checkNotNull(dao.getDatabaseById(id))
        check(MdbxOperationJournal.source(current) == expected) { "MDBX source changed during refresh" }
        if (complete && current.lastSyncStatus != MdbxSyncStatus.PENDING_UPLOAD.name) return@timedPublication true
        locks.withLock(id) { flushLocked(id, expected, authorize, afterStage = stage) }
    }

    // Cumulative offsets include lock contention and repeated batches. Never log provider
    // messages, document identifiers or credentials in the exported diagnostics.
    private suspend fun timedPublication(
        operation: String,
        block: suspend (suspend (String) -> Unit) -> Boolean
    ): Boolean {
        val start = elapsedRealtime()
        val stages = StringBuilder()
        var outcome = "interrupted"
        try {
            val complete = withContext(Dispatchers.IO) {
                block { stage -> stages.append(" $stage=").append(elapsedRealtime() - start) }
            }
            outcome = if (complete) "complete" else "pending"
            return complete
        } catch (error: Exception) {
            outcome = error.javaClass.simpleName
            throw error
        } finally {
            MdbxDiagLogger.append("[MDBX2][external-$operation] at=${System.currentTimeMillis()} " +
                "result=$outcome totalMs=${elapsedRealtime() - start} offsetsMs=$stages")
        }
    }

    private suspend fun flushLocked(
        id: Long,
        expectedSource: String? = null,
        authorize: () -> Unit = mdbxAttachmentAuthorization(),
        refresh: Boolean = false,
        observed: StreamFingerprint? = null,
        afterStage: suspend (String) -> Unit
    ): Boolean {
            authorize()
            val initial = checkNotNull(dao.getDatabaseById(id))
            require(initial.sourceTypeEnum == MdbxSourceType.LOCAL_EXTERNAL)
            val identity = MdbxOperationJournal.source(initial)
            check(expectedSource == null || identity == expectedSource) { "MDBX source changed during refresh" }
            fun source() {
                authorize()
                val current = checkNotNull(dao.getDatabaseByIdForNativeCheck(id))
                check(MdbxOperationJournal.source(current) == identity) { "Publication source changed; recovery retained" }
            }
            var included: StreamFingerprint? = null
            var lineage: String? = null
            var state = sessions.withPublicationVault(id) { row, vault ->
                source()
                val current = states.ensure(row, vault.info().vaultId)
                val checkpoint = MdbxPublicationState.Checkpoint(vault.incrementalSyncCheckpoint())
                val noExternalAssets = vault.listExternalBlobReferences(null, 1u).let { it.items.isEmpty() && it.nextCursor == null }
                if (current.batch == null && noExternalAssets) included = MdbxExternalPublicationBaselines.matching(
                    identity, vault.info().vaultId, checkpoint.native())
                val unchanged = observed != null && included?.sameAs(observed) == true
                if (current.batch != null) current else if ((!refresh || unchanged) && current.confirmed?.commits == checkpoint.commits) {
                    source(); dao.updateSyncSuccess(id, MdbxSyncStatus.IN_SYNC.name, System.currentTimeMillis())
                    current
                } else {
                    val batchId = UUID.randomUUID().toString()
                    val directory = batchDirectory(row, batchId)
                    check(directory.mkdirs())
                    val snapshot = File(directory, "snapshot.mdbx")
                    // This contains native current/history/snapshot blobs. Never build it on the save path.
                    vault.createBackup(snapshot.path)
                    val afterBackup = vault.incrementalSyncCheckpoint()
                    check(afterBackup.commitInventory == checkpoint.commits) { "Publication base changed during backup" }
                    MdbxExternalPublicationBaselines.observedRead(identity, current.vaultId,
                        checkpoint.native(), afterBackup)
                    val files = materials(directory)
                    // Even without a prior confirmation, a byte-identical frozen backup already
                    // includes the document. The provider rechecks it under its own write lock.
                    if (noExternalAssets && included == null) {
                        included = files.single { it.relative == snapshot.name }.fingerprint()
                    }
                    lineage = MdbxExternalPublicationBaselines.trackSnapshot(identity, current.vaultId,
                        afterBackup, batchId, included)
                    current.copy(batch = MdbxPublicationState.Batch(batchId, checkpoint, files))
                        .also { source(); states.write(row, it) }
                }
            }
            if (state.batch == null) {
                return true
            }
            afterStage("prepared")
            val directory = batchDirectory(initial, checkNotNull(state.batch).id)
            val snapshot = File(directory, "snapshot.mdbx")
            try {
                val batch = checkNotNull(state.batch)
                var mergedRemote = true
                val prepared = batch.phase == "prepared"
                var snapshotCheckpoint = batch.checkpoint
                if (prepared) {
                    verify(directory, batch.files)
                    if (lineage == null) {
                        val frozen = MdbxExternalPublicationBaselines.preparedSnapshot(identity, state.vaultId, batch.id)
                        included = frozen?.included
                        lineage = frozen?.lineage
                    }
                    source()
                }
                if (prepared || batch.phase == "merging") {
                    // A prepared complete backup was made under the native lease and its encrypted
                    // journal records every material hash. Only an interrupted mutable merge needs reopening.
                    if (!prepared) snapshotCheckpoint = sessions.readPublicationFile(initial, snapshot) { vault ->
                        check(vault.info().vaultId == state.vaultId)
                        MdbxPublicationState.Checkpoint(vault.incrementalSyncCheckpoint())
                    }
                    mergedRemote = storage.publishWithMerge(initial, snapshot, knownIncludedFingerprint = included,
                        isPortableSnapshot = prepared, beforeMerge = {
                            // Opening or reading the provider can fail without touching the backup.
                            // Mark it mutable only before the first sidecar or database merge.
                            source()
                            if (state.batch?.phase == "prepared") {
                                state = state.copy(batch = batch.copy(phase = "merging"))
                                states.write(initial, state)
                                afterStage("merging")
                                source()
                            }
                        }, prepareUpload = { portable, observed ->
                            source()
                            val upload = File(directory, "upload.mdbx")
                            portable.inputStream().use { input ->
                                upload.outputStream().use { output ->
                                    input.copyTo(output, 64 * 1024)
                                    output.fd.sync()
                                }
                            }
                            val files = if (portable == snapshot) {
                                val copied = material(directory, upload)
                                val original = batch.files.single { it.relative == snapshot.name }
                                require(copied == original.copy(relative = upload.name)) { "Publication snapshot changed" }
                                batch.files + copied
                            } else materials(directory)
                            state = state.copy(batch = batch.copy(phase = "publishing",
                                files = files, published = snapshotCheckpoint,
                                previousTarget = storage.fingerprintKey(observed), upload = files.single { it.relative == upload.name }))
                            source()
                            states.write(initial, state)
                            afterStage("before-write")
                            source()
                            upload
                        }) { remote ->
                        source()
                        sessions.readPublicationFile(initial, snapshot) { vault ->
                            check(vault.info().vaultId == state.vaultId)
                            sessions.mergePublicationFile(initial, snapshot, remote, vault).also {
                                snapshotCheckpoint = MdbxPublicationState.Checkpoint(vault.incrementalSyncCheckpoint())
                            }
                        }
                    }.mergedRemote
                } else if (batch.phase == "publishing") {
                    verify(directory, batch.files)
                    val upload = checkNotNull(batch.upload)
                    storage.publishPrepared(initial, resolve(directory, upload.relative), snapshot,
                        checkNotNull(batch.previousTarget), ::source)
                } else { check(batch.phase == "published"); verify(directory, batch.files) }
                state = state.copy(batch = checkNotNull(state.batch).copy(phase = "published"))
                source(); states.write(initial, state)
                afterStage("published")
                // Network/provider work is finished. Reconcile this frozen batch under the short local lease.
                val complete = sessions.withPublicationVault(id) { row, vault ->
                    source(); check(vault.info().vaultId == state.vaultId)
                    val beforeApply = vault.incrementalSyncCheckpoint()
                    val includesPreparedBase = beforeApply == checkNotNull(state.batch).checkpoint.native() ||
                        (lineage != null && lineage == MdbxExternalPublicationBaselines.lineage(identity, state.vaultId, beforeApply))
                    if (mergedRemote || !includesPreparedBase) {
                        storage.mergeSidecarIntoWorkingCopy(snapshot, File(row.resolvedActiveFilePath()))
                        // Imported inventory is not necessarily topological. Only a complete single
                        // segment is eligible; paging could omit a parent in a later segment.
                        if (!includesPreparedBase || !applyCompleteSnapshotDelta(row, snapshot, vault,
                                checkNotNull(state.batch).checkpoint.native(), ::source)) {
                            source()
                            sessions.mergePublicationFile(row, File(row.resolvedActiveFilePath()), snapshot, vault)
                        }
                    }
                    val published = checkNotNull(state.batch?.published)
                    val current = MdbxPublicationState.Checkpoint(vault.incrementalSyncCheckpoint())
                    source()
                    val fingerprint = state.batch?.upload?.fingerprint()
                    if (fingerprint != null) MdbxExternalPublicationBaselines.verified(identity, state.vaultId, current.native(), fingerprint)
                    val confirmed = state.copy(confirmed = published, batch = null)
                    states.write(row, confirmed)
                    val complete = current.commits == published.commits
                    if (complete && fingerprint != null) states.rememberDocument(row, confirmed, current, fingerprint)
                    dao.updateSyncSuccess(id, if (complete) MdbxSyncStatus.IN_SYNC.name else MdbxSyncStatus.PENDING_UPLOAD.name,
                        System.currentTimeMillis())
                    complete
                }
                check(directory.canonicalFile.parentFile == states.directory(initial).canonicalFile)
                directory.deleteRecursively()
                afterStage("reconciled")
                return complete
            } catch (error: Throwable) {
                source(); dao.updateSyncStatus(id, MdbxSyncStatus.FAILED.name, "External publication pending")
                throw error
            }
    }

    /** The snapshot cloned this exact base. Never apply an incomplete page to the live copy. */
    private fun applyCompleteSnapshotDelta(row: LocalMdbxDatabase, snapshot: File,
        target: uniffi.mdbx_ffi.MdbxVault, base: uniffi.mdbx_ffi.MdbxIncrementalSyncCheckpoint,
        authorize: () -> Unit): Boolean = sessions.readPublicationFile(row, snapshot) { source ->
        check(source.info().vaultId == target.info().vaultId)
        val segment = File(snapshot.parentFile, "apply-${UUID.randomUUID()}.mdbxsync")
        try {
            authorize()
            val exported = source.exportIncrementalSyncSegment(segment.path, base, null, 256u)
            if (!exported.isLast) return@readPublicationFile false
            authorize(); MdbxSourceLease.active()!!.beforeWrite()
            val applied = target.applyIncrementalSyncSegment(segment.path, base, null)
            check(applied.missingParentCount == 0u && applied.result == exported.result && applied.nextResume == null)
            true
        } finally { segment.delete() }
    }

    private fun batchDirectory(source: LocalMdbxDatabase, id: String): File {
        require(UUID.fromString(id).toString() == id)
        // Android may expose the same private directory via /data/user/0 and /data/data.
        // Record and verify relative names against the same root, including on recovery.
        val root = states.directory(source).canonicalFile
        return File(root, id).also { require(it.canonicalFile == it) }
    }
    private fun resolve(directory: File, relative: String): File = File(directory, relative).canonicalFile.also {
        require(it.path.startsWith(directory.canonicalPath + File.separator))
    }
    private fun MdbxPublicationState.Material.fingerprint() =
        StreamFingerprint(bytes, sha256.chunked(2).map { it.toInt(16).toByte() }.toByteArray())

    private fun material(directory: File, file: File): MdbxPublicationState.Material {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val bytes = ByteArray(64 * 1024)
            while (true) { val count = input.read(bytes); if (count < 0) break; digest.update(bytes, 0, count) }
        }
        return MdbxPublicationState.Material(file.relativeTo(directory).invariantSeparatorsPath,
            file.length(), digest.digest().joinToString("") { "%02x".format(it) })
    }
    private fun materials(directory: File) = directory.walkTopDown().filter { it.isFile &&
        (it.relativeTo(directory).invariantSeparatorsPath.startsWith("snapshot.mdbx") || it.name == "upload.mdbx") &&
        !it.name.endsWith("-shm") && !it.name.endsWith("-wal") }.map { material(directory, it) }.toList()
    private fun verify(directory: File, files: List<MdbxPublicationState.Material>) {
        require(files.isNotEmpty())
        files.forEach { require(material(directory, resolve(directory, it.relative)) == it) { "Publication material changed; recovery retained" } }
    }
}
