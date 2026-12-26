package takagi.ru.monica.repository

import android.content.Context
import android.net.Uri
import android.util.Base64
import java.io.File
import java.text.Normalizer
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import takagi.ru.monica.data.LocalMdbxDatabase
import takagi.ru.monica.data.LocalMdbxDatabaseDao
import takagi.ru.monica.data.MdbxEngineType
import takagi.ru.monica.data.MdbxSourceType
import takagi.ru.monica.data.MdbxSyncCheckpointState
import takagi.ru.monica.data.MdbxSyncStatus
import takagi.ru.monica.data.MdbxTigaMode
import takagi.ru.monica.data.MdbxUnlockMethod
import takagi.ru.monica.data.resolvedActiveFilePath
import takagi.ru.monica.mdbx.MdbxDiagLogger
import takagi.ru.monica.security.SecurityManager
import uniffi.mdbx_ffi.MdbxVault
import uniffi.mdbx_ffi.MdbxTigaScope
import uniffi.mdbx_ffi.MdbxTigaScopeType
import uniffi.mdbx_ffi.MdbxWriteCommand
import uniffi.mdbx_ffi.MdbxDeviceAssurance
import uniffi.mdbx_ffi.MdbxDeviceContext
import uniffi.mdbx_ffi.createVaultWithTigaMode
import uniffi.mdbx_ffi.openVault
import uniffi.mdbx_ffi.openVaultWithPasswordSecurityKey
import uniffi.mdbx_ffi.openVaultWithSecurityKey
import uniffi.mdbx_ffi.MdbxTigaMode as RustTigaMode

internal class Mdbx2VaultSessionExecutor(
    context: Context,
    private val databaseDao: LocalMdbxDatabaseDao,
    private val securityManager: SecurityManager,
    private val externalStorage: Mdbx2ExternalStorage = Mdbx2ExternalStorage(context)
) {
    private val appContext = context.applicationContext
    private val writers = MdbxWorkingCopyWriter(appContext, securityManager)
    private val publicationState = MdbxPublicationState(appContext, securityManager)

    private val deviceId: String by lazy {
        val preferences = appContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
        preferences.getString(DEVICE_ID_KEY, null)?.takeIf { it.isNotBlank() }
            ?: "monica-android-${UUID.randomUUID()}".also { generated ->
                preferences.edit().putString(DEVICE_ID_KEY, generated).apply()
            }
    }

    suspend fun createInitializedVaultFile(
        tigaMode: MdbxTigaMode,
        password: String
    ): File = createInitializedVaultFile(
        tigaMode = tigaMode,
        credential = MdbxVaultCredential(
            unlockMethod = MdbxUnlockMethod.MASTER_PASSWORD,
            password = password
        )
    )

    suspend fun createInitializedVaultFile(
        tigaMode: MdbxTigaMode,
        credential: MdbxVaultCredential
    ): File = withContext(Dispatchers.IO) {
        MdbxClientModePolicy.requireSupported(appContext, tigaMode)
        Mdbx2NativeRuntime.ensureLoaded()
        // Native setup consumes the byte arrays synchronously, but callers may
        // still need their key-file selection after creation (for example to
        // persist its fingerprint or retry an external publication).  Work on
        // private copies and wipe only those copies on every exit path.
        val workingCredential = credential.copy(
            keyFileBytes = credential.keyFileBytes?.clone(),
            deviceKeyBytes = credential.deviceKeyBytes?.clone()
        )
        try {
            validateCredential(workingCredential)
            val directory = File(appContext.filesDir, MDBX2_DIRECTORY).also { target ->
                check(target.exists() || target.mkdirs()) { "Cannot create MDBX2 directory" }
            }
            val file = File(directory, "${UUID.randomUUID()}.mdbx")
            val bootstrapPassword = normalizePassword(
                workingCredential.password?.takeIf { it.isNotEmpty() }
                    ?: "mdbx2-bootstrap-${UUID.randomUUID()}"
            )
            val vault = try {
                createVaultWithTigaMode(
                    path = file.absolutePath,
                    password = bootstrapPassword,
                    deviceId = deviceId,
                    mode = tigaMode.toRustMode()
                )
            } catch (error: Throwable) {
                deleteVaultArtifacts(file)
                val mapped = Mdbx2ErrorMapper.createFailure(error)
                MdbxDiagLogger.append(
                    "[MDBX2][create] failed kind=${mapped.kind.name} chain=${error.toDiagnosticChain()}"
                )
                throw mapped
            }
            var vaultClosed = false
            fun closeVault() {
                if (!vaultClosed) {
                    runCatching { vault.close() }
                    vaultClosed = true
                }
            }
            try {
                val rootProjectId = rootProjectId(vault.info().vaultId)
                vault.executeWriteOperation(
                    operationId = UUID.randomUUID().toString(),
                    operationKind = "monica-initialize",
                    commands = listOf(
                        MdbxWriteCommand.CreateProject(
                            projectId = rootProjectId,
                            title = ROOT_PROJECT_TITLE
                        )
                    )
                )
                configureRequestedUnlockMethod(vault, workingCredential)
            } catch (error: Throwable) {
                closeVault()
                deleteVaultArtifacts(file)
                val mapped = Mdbx2ErrorMapper.createFailure(error)
                MdbxDiagLogger.append(
                    "[MDBX2][create] failed kind=${mapped.kind.name} chain=${error.toDiagnosticChain()}"
                )
                throw mapped
            } finally {
                closeVault()
            }
            file
        } finally {
            workingCredential.keyFileBytes?.fill(0)
            workingCredential.deviceKeyBytes?.fill(0)
        }
    }

    suspend fun deleteOwnedVaultFile(file: File): Boolean = withContext(Dispatchers.IO) {
        val directory = ownedVaultDirectory()
        val candidate = runCatching { file.canonicalFile }.getOrNull() ?: return@withContext false
        if (candidate.parentFile != directory || candidate.extension.lowercase() != "mdbx") {
            return@withContext false
        }
        Mdbx2NativeReadSessions.clear()
        val blobStoreSidecars = listOf("blobs", "leases", "transfers").map { suffix ->
            File(directory, "${candidate.name}.$suffix").canonicalFile
        }
        if (blobStoreSidecars.any { sidecar -> sidecar.parentFile != directory }) {
            return@withContext false
        }
        val sidecarsDeleted = blobStoreSidecars
            .map { sidecar -> !sidecar.exists() || sidecar.deleteRecursively() }
            .all { deleted -> deleted }
        val manifest = File(directory, "${candidate.name}.backup.json")
        sidecarsDeleted && (!manifest.exists() || manifest.delete()) && deleteVaultArtifacts(candidate)
    }

    internal fun isOwnedVaultFile(file: File): Boolean {
        val candidate = runCatching { file.canonicalFile }.getOrNull() ?: return false
        return candidate.parentFile == ownedVaultDirectory() &&
            candidate.extension.equals("mdbx", ignoreCase = true)
    }

    suspend fun <T> withVault(
        databaseId: Long,
        block: suspend (LocalMdbxDatabase, MdbxVault) -> T
    ): T = withVaultInternal(databaseId, mutating = false, block)

    /** Pure reads share a Rust unlock while its disclosure policy and app lifecycle permit. */
    suspend fun <T> withNativeReadVault(
        databaseId: Long,
        scope: MdbxTigaScope = MdbxTigaScope(MdbxTigaScopeType.VAULT, null),
        block: suspend (LocalMdbxDatabase, MdbxVault) -> T
    ): T = withNativeReadVault(databaseId, listOf(scope), block)

    /** Each entry is disclosed independently. The shortest native policy bounds reuse of the handle. */
    suspend fun <T> withNativeReadVault(
        databaseId: Long,
        scopes: List<MdbxTigaScope>,
        block: suspend (LocalMdbxDatabase, MdbxVault) -> T
    ): T = withContext(Dispatchers.IO) {
        Mdbx2NativeRuntime.ensureLoaded()
        vaultLocks.getOrPut(databaseId) { Mutex() }.withLock {
            val database = requireDatabase(databaseId)
            val file = resolveLocalFile(database)
            if (!file.isFile) throw Mdbx2ErrorMapper.fileMissing()
            writers.withLock(file) {
            Mdbx2NativeReadSessions.read(database, file,
                open = { openVaultForRead(database, file) },
                scopes = scopes,
                block = { vault ->
                    val lease = MdbxSourceLease(database, databaseDao, vault, kotlinx.coroutines.currentCoroutineContext())
                    withContext(lease.context()) {
                        lease.beforeWrite()
                        val before = if (database.sourceTypeEnum == MdbxSourceType.LOCAL_EXTERNAL)
                            vault.incrementalSyncCheckpoint() else null
                        block(database, vault).also {
                            lease.verifySource()
                            if (before != null) MdbxExternalPublicationBaselines.observedRead(
                                MdbxOperationJournal.source(database), vault.info().vaultId, before, vault.incrementalSyncCheckpoint())
                        }
                    }
                })
            }
        }
    }

    suspend fun <T> withMutatingVault(
        databaseId: Long,
        block: suspend (LocalMdbxDatabase, MdbxVault) -> T
    ): T = withVaultInternal(databaseId, mutating = true, block)

    internal suspend fun <T> withReceiptVault(databaseId: Long,
        block: suspend (LocalMdbxDatabase, MdbxVault) -> T): T =
        if (MdbxPublicationBoundary.mode == MdbxPublicationBoundary.Mode.LOCAL_COMMIT)
            withNativeReadVault(databaseId, block = block)
        else withMutatingVault(databaseId, block)

    internal suspend fun <T> withPublicationVault(databaseId: Long,
        block: suspend (LocalMdbxDatabase, MdbxVault) -> T): T =
        MdbxPublicationBoundary.transport { withMutatingVault(databaseId, block) }

    internal fun <T> readPublicationFile(database: LocalMdbxDatabase, file: File, block: (MdbxVault) -> T): T {
        val vault = openVaultForDatabase(database, file)
        return try { block(vault) } finally { vault.close() }
    }

    internal fun mergePublicationFile(database: LocalMdbxDatabase, file: File, remote: File,
        vault: MdbxVault? = null): Int = mergeExternalRevision(database, file, remote, vault)

    /** Capture lifecycle and source before waiting on a journal, native lock or publication. */
    suspend fun userWriteAuthorization(databaseId: Long): () -> Unit {
        val session = mdbxAttachmentAuthorization()
        val request = kotlinx.coroutines.currentCoroutineContext()
        val source = withContext(Dispatchers.IO) { MdbxOperationJournal.source(requireDatabase(databaseId)) }
        return {
            request.ensureActive(); session()
            val current = checkNotNull(databaseDao.getDatabaseByIdForNativeCheck(databaseId))
            check(MdbxOperationJournal.source(current) == source) { "MDBX source changed; retry from the current database" }
        }
    }

    suspend fun <T> withUserMutatingVault(databaseId: Long,
        block: suspend (LocalMdbxDatabase, MdbxVault) -> T): T {
        val authorize = userWriteAuthorization(databaseId)
        return withMutatingVault(databaseId) { database, vault ->
            authorize()
            withContext(MdbxUserWriteIntent.context(authorize)) { block(database, vault) }
                .also { authorize() }
        }
    }

    suspend fun <T> withAutofillReadVault(
        databaseId: Long,
        checkActive: () -> Unit,
        block: suspend (LocalMdbxDatabase, MdbxVault, String, () -> Unit) -> T,
    ): T = withIsolatedReadVault(databaseId, checkActive, block)

    /** A fresh request-owned native handle. No handle or disclosure permission is retained. */
    suspend fun <T> withIsolatedReadVault(
        databaseId: Long,
        checkActive: () -> Unit,
        block: suspend (LocalMdbxDatabase, MdbxVault, String, () -> Unit) -> T,
    ): T = withContext(Dispatchers.IO) {
        val generation = SecurityManager.dataReadGeneration.value
        val requestContext = kotlinx.coroutines.currentCoroutineContext()
        fun checkRequest() {
            requestContext.ensureActive()
            checkActive()
            check(SecurityManager.dataReadGeneration.value == generation) { "MDBX read request expired" }
        }
        checkRequest()
        Mdbx2NativeRuntime.ensureLoaded()
        vaultLocks.getOrPut(databaseId) { Mutex() }.withLock {
            checkRequest()
            val database = requireDatabase(databaseId)
            val file = resolveLocalFile(database)
            fun identity(current: LocalMdbxDatabase): String {
                val target = resolveLocalFile(current).canonicalFile
                val attrs = java.nio.file.Files.readAttributes(target.toPath(),
                    java.nio.file.attribute.BasicFileAttributes::class.java)
                val inode = checkNotNull(attrs.fileKey()) { "MDBX file identity unavailable" }.toString()
                return mdbxAutofillDigest(listOf(current.id.toString(), target.path, inode,
                    current.engineType, current.sourceType, current.sourceId?.toString(), current.filePath,
                    current.workingCopyPath, current.externalTreeUri, current.encryptedPassword,
                    current.unlockMethod, current.keyFileUri, current.keyFileFingerprint, current.tigaMode,
                    current.lastSyncedAt?.toString()))
            }
            val namespace = identity(database)
            checkRequest()
            val credential = credentialForDatabase(database)
            val vault = try {
                writers.withLock(file) {
                    checkRequest()
                    openVaultWithCredential(file, credential, preserveOriginal = true)
                }
            } finally {
                credential.keyFileBytes?.fill(0); credential.deviceKeyBytes?.fill(0)
            }
            try {
                checkRequest()
                val result = block(database, vault, namespace, ::checkRequest)
                check(namespace == identity(requireDatabase(databaseId))) { "MDBX source changed" }
                checkRequest()
                result
            } finally { vault.close() }
        }
    }

    /** Do not clear edits made during network I/O or while the UI imports the result. */
    suspend fun completeRemoteSync(databaseId: Long, report: Mdbx2RemoteSyncReport): MdbxSyncStatus =
        withContext(Dispatchers.IO) {
            Mdbx2NativeRuntime.ensureLoaded()
            val published = requireNotNull(report.publishedCheckpoint)
            val syncedCommitInventory = report.syncedCommitInventory ?: published.commitInventory
            vaultLocks.getOrPut(databaseId) { Mutex() }.withLock {
                val database = requireDatabase(databaseId)
                val file = resolveLocalFile(database)
                if (!file.isFile) throw Mdbx2ErrorMapper.fileMissing()
                writers.withLock(file) {
                val source = MdbxOperationJournal.source(database)
                val readCheckpoint: (MdbxVault) -> MdbxSyncCheckpointState = { vault ->
                    require(vault.info().vaultId == report.vaultId) {
                        "MDBX2 vault identity changed before synchronization completed"
                    }
                    val checkpoint = vault.incrementalSyncCheckpoint()
                    MdbxSyncCheckpointState(checkpoint.commitInventory, checkpoint.deltaInventory)
                }
                val current = Mdbx2NativeReadSessions.read(database, file,
                    open = { openVaultForRead(database, file) }, block = readCheckpoint)
                val status = when {
                    report.conflicts > 0 -> MdbxSyncStatus.CONFLICT
                    report.blockedStreams > 0 -> MdbxSyncStatus.REMOTE_CHANGED
                    // Ordinary reads can append security-audit deltas without editing data.
                    // Keep their transport cursor pending, but base the visible dirty state
                    // on committed changes, including edits made during remote apply/import.
                    current.commitInventory != syncedCommitInventory -> MdbxSyncStatus.PENDING_UPLOAD
                    else -> MdbxSyncStatus.IN_SYNC
                }
                check(source == MdbxOperationJournal.source(requireDatabase(databaseId))) { "MDBX source changed before acknowledgement" }
                publicationState.confirm(database, requireNotNull(report.vaultId),
                    uniffi.mdbx_ffi.MdbxIncrementalSyncCheckpoint(published.commitInventory, published.deltaInventory))
                // The checkpoint check and status update share the same lock as native edits.
                databaseDao.updateRemoteSyncSuccess(databaseId, status.name, System.currentTimeMillis())
                status
                }
            }
        }

    suspend fun createExternalDocument(
        treeUri: Uri,
        displayName: String,
        workingCopy: File
    ): Mdbx2ExternalDocument = externalStorage.createDocument(treeUri, displayName, workingCopy)

    suspend fun deleteCreatedExternalDocument(document: Mdbx2ExternalDocument) {
        externalStorage.deleteCreatedDocument(document)
    }

    suspend fun copyExternalDocumentToOwnedFile(
        sourceUri: Uri,
        sourceTreeUri: Uri? = null
    ): File = withContext(Dispatchers.IO) {
        val directory = ownedVaultDirectory().also { target ->
            check(target.exists() || target.mkdirs()) { "Cannot create MDBX2 directory" }
        }
        val target = File(directory, "${UUID.randomUUID()}.mdbx")
        externalStorage.copyDocumentToOwnedFile(sourceUri, target, sourceTreeUri)
        target
    }

    suspend fun inspectVaultFormat(file: File): String? = withContext(Dispatchers.IO) {
        Mdbx2NativeRuntime.ensureLoaded()
        uniffi.mdbx_ffi.inspectVaultMigration(file.absolutePath).formatVersion
    }

    suspend fun validatePasswordVaultFile(file: File, password: String) {
        validateVaultFile(file, MdbxVaultCredential(MdbxUnlockMethod.MASTER_PASSWORD, password))
    }

    suspend fun validateVaultFile(file: File, credential: MdbxVaultCredential): MdbxTigaMode =
        withContext(Dispatchers.IO) {
            Mdbx2NativeRuntime.ensureLoaded()
            val workingCredential = credential.copy(
                keyFileBytes = credential.keyFileBytes?.clone(),
                deviceKeyBytes = credential.deviceKeyBytes?.clone()
            )
            try {
                val vault = openVaultWithCredential(file, workingCredential)
                try {
                    MdbxTigaMode.valueOf(vault.resolveTigaPolicy(MdbxTigaScope(MdbxTigaScopeType.VAULT, null)).profile.name)
                } finally { vault.close() }
            } finally {
                workingCredential.keyFileBytes?.fill(0)
                workingCredential.deviceKeyBytes?.fill(0)
            }
        }

    internal suspend fun <T> withPublishedRemoval(databaseId: Long, block: suspend () -> T): T = withContext(Dispatchers.IO) {
        val source = requireDatabase(databaseId)
        val identity = if (resolveLocalFile(source).isFile) MdbxOperationJournal.source(source) else null
        suspend fun remove(): T = vaultLocks.getOrPut(databaseId) { Mutex() }.withLock {
            val row = requireDatabase(databaseId)
            check(if (identity != null) MdbxOperationJournal.source(row) == identity else row == source) {
                "Vault changed before removal; refresh and retry"
            }
            val file = resolveLocalFile(row)
            writers.withLock(file) {
                Mdbx2NativeReadSessions.invalidate(databaseId)
                if (row.sourceTypeEnum != MdbxSourceType.LOCAL_INTERNAL) {
                    val vault = openVaultForRead(row, file)
                    try {
                        val state = publicationState.read(row)
                        check(state?.batch == null && state?.confirmed?.commits == vault.incrementalSyncCheckpoint().commitInventory) {
                            "Local changes are not confirmed at their destination. Sync before removing this vault; local data was retained."
                        }
                    } finally { vault.close() }
                }
                block()
            }
        }
        if (source.sourceTypeEnum == MdbxSourceType.LOCAL_EXTERNAL)
            MdbxExternalPublicationQueue(appContext, databaseDao, securityManager).withRequiredWrite(databaseId) { remove() }
        else remove()
    }

    suspend fun flushExternalWorkingCopy(databaseId: Long, onlyIfPending: Boolean) {
        val database = withContext(Dispatchers.IO) { requireDatabase(databaseId) }
        if (database.sourceTypeEnum != MdbxSourceType.LOCAL_EXTERNAL) return
        // Room flags are hints: the durable native checkpoint is the authority.
        MdbxExternalPublicationQueue(appContext, databaseDao, securityManager).withRequiredWrite(databaseId) {
            withPublicationVault(databaseId) { row, vault ->
                val checkpoint = vault.incrementalSyncCheckpoint()
                val baseline = publicationState.read(row)
                if (!onlyIfPending || baseline?.confirmed?.commits != checkpoint.commitInventory ||
                    row.lastSyncStatus != MdbxSyncStatus.IN_SYNC.name) {
                    publishExternal(row, resolveLocalFile(row), vault, checkpoint)
                }
            }
        }
    }

    suspend fun refreshExternalWorkingCopy(databaseId: Long) {
        val database = withContext(Dispatchers.IO) { requireDatabase(databaseId) }
        require(database.sourceTypeEnum == MdbxSourceType.LOCAL_EXTERNAL)
        // Merge under the native file lease. Never replace an independently committed working copy.
        MdbxExternalPublicationQueue(appContext, databaseDao, securityManager).withRequiredWrite(databaseId) {
            withPublicationVault(databaseId) { row, vault ->
                publishExternal(row, resolveLocalFile(row), vault, vault.incrementalSyncCheckpoint())
            }
        }
    }

    private suspend fun <T> withVaultInternal(
        databaseId: Long,
        mutating: Boolean,
        block: suspend (LocalMdbxDatabase, MdbxVault) -> T
    ): T = withContext(Dispatchers.IO) {
        Mdbx2NativeRuntime.ensureLoaded()
        val row = requireDatabase(databaseId)
        if (mutating && MdbxPublicationBoundary.mode == MdbxPublicationBoundary.Mode.REQUIRED &&
            row.sourceTypeEnum == MdbxSourceType.LOCAL_EXTERNAL) {
            MdbxExternalPublicationQueue(appContext, databaseDao, securityManager).withRequiredWrite(databaseId) {
                withVaultLocked(databaseId, mutating, block)
            }
        } else withVaultLocked(databaseId, mutating, block)
    }

    private suspend fun <T> withVaultLocked(databaseId: Long, mutating: Boolean,
        block: suspend (LocalMdbxDatabase, MdbxVault) -> T): T =
        vaultLocks.getOrPut(databaseId) { Mutex() }.withLock {
            val database = requireDatabase(databaseId)
            val file = resolveLocalFile(database)
            if (!file.isFile) throw Mdbx2ErrorMapper.fileMissing()
            writers.withLock(file) {
            if (mutating) {
                // Editing already authenticated this source. Reuse that handle only while
                // the native policy, lifecycle, credentials and file revision still allow it.
                // The guarded native operation remains responsible for write authorization
                // and the transaction's expected revision; retention grants neither.
                Mdbx2NativeReadSessions.read(database, file,
                    open = { openVaultForRead(database, file) }) { vault ->
                    executeWithVault(database, file, vault, mutating = true, borrowed = true, block)
                }
            } else {
                Mdbx2NativeReadSessions.invalidate(databaseId)
                executeWithVault(database, file, openVaultForRead(database, file),
                    mutating = false, borrowed = false, block)
            }
            }
        }

    private suspend fun <T> executeWithVault(
        database: LocalMdbxDatabase,
        file: File,
        vault: MdbxVault,
        mutating: Boolean,
        borrowed: Boolean,
        block: suspend (LocalMdbxDatabase, MdbxVault) -> T,
    ): T {
        var writerStarted = false
        try {
            if (mutating) { writers.begin(file, vault); writerStarted = true }
            val lease = MdbxSourceLease(database, databaseDao, vault, kotlinx.coroutines.currentCoroutineContext())
            return withContext(lease.context()) {
                lease.beforeWrite()
                // A receipt only proves the local commit. Recover a failed/pending SAF publication
                // before reading a result or clearing any recovery intent on this connection.
                if (mutating && MdbxPublicationBoundary.mode == MdbxPublicationBoundary.Mode.REQUIRED &&
                    database.sourceTypeEnum == MdbxSourceType.LOCAL_EXTERNAL &&
                    database.lastSyncStatus in setOf(MdbxSyncStatus.PENDING_UPLOAD.name, MdbxSyncStatus.FAILED.name)) {
                    publishExternal(database, file, vault)
                }
                val before = if (mutating) vault.incrementalSyncCheckpoint() else null
                val statusBefore = requireDatabase(database.id)
                if (mutating && database.sourceTypeEnum != MdbxSourceType.LOCAL_INTERNAL) {
                    val state = publicationState.ensure(database, vault.info().vaultId)
                    if (database.sourceTypeEnum == MdbxSourceType.LOCAL_EXTERNAL) {
                        publicationState.restoreDocument(database, state, checkNotNull(before))
                    }
                }
                // Persist before entering native, so a failed post-commit checkpoint or process
                // termination cannot leave a remote/external vault falsely marked IN_SYNC.
                if (mutating && MdbxPublicationBoundary.mode != MdbxPublicationBoundary.Mode.TRANSPORT &&
                    database.sourceTypeEnum != MdbxSourceType.LOCAL_INTERNAL) {
                    lease.verifySource()
                    databaseDao.updateSyncStatus(database.id, MdbxSyncStatus.PENDING_UPLOAD.name, null)
                }
                var failure: Throwable? = null
                try { block(database, vault).also { lease.verifySource() } }
                catch (error: Throwable) { failure = error; throw error }
                finally {
                    try {
                        lease.verifySource()
                        val changed = mutating && before != vault.incrementalSyncCheckpoint()
                        if (MdbxPublicationBoundary.mode == MdbxPublicationBoundary.Mode.TRANSPORT) {
                            // The publication coordinator owns confirmation and the visible state.
                        } else if (changed) withContext(kotlinx.coroutines.NonCancellable) {
                            finalizeMutation(database, file, vault, before)
                        } else if (mutating && database.sourceTypeEnum != MdbxSourceType.LOCAL_INTERNAL) {
                            withContext(kotlinx.coroutines.NonCancellable) {
                                lease.verifySource()
                                databaseDao.updateSyncStatus(database.id, statusBefore.lastSyncStatus, statusBefore.lastSyncError)
                            }
                        }
                    } catch (finalizeError: Throwable) {
                        Mdbx2NativeReadSessions.invalidate(database.id)
                        if (failure != null) failure.addSuppressed(finalizeError) else throw finalizeError
                    }
                }
            }
        } finally {
            try { if (writerStarted) writers.finish(file, vault) }
            catch (error: Throwable) { Mdbx2NativeReadSessions.invalidate(database.id); throw error }
            finally { if (!borrowed) vault.close() }
        }
    }

    private fun openVaultForRead(database: LocalMdbxDatabase, file: File): MdbxVault = try {
        openVaultForDatabase(database, file)
    } catch (error: Throwable) {
        val mapped = Mdbx2ErrorMapper.openFailure(error)
        MdbxDiagLogger.append(
            "[MDBX2][open] failed databaseId=${database.id} kind=${mapped.kind.name} cause=${error::class.java.simpleName}"
        )
        throw mapped
    }

    private fun decryptPassword(database: LocalMdbxDatabase): String {
        if (!database.unlockMethodEnum.requiresPassword()) return ""
        return try {
            database.encryptedPassword
                ?.takeIf { it.isNotBlank() }
                ?.let(securityManager::decryptData)
                .orEmpty()
        } catch (error: Throwable) {
            throw Mdbx2ErrorMapper.credentialUnavailable(error)
        }
    }

    private fun openVaultForDatabase(
        database: LocalMdbxDatabase,
        file: File
    ): MdbxVault {
        MdbxClientModePolicy.requireSupported(appContext, database)
        val credential = credentialForDatabase(database)
        return try {
            if (file.canonicalPath == resolveLocalFile(database).canonicalPath)
                writers.open(file) { actor -> openVaultWithCredential(file, credential, actor, preserveOriginal = true) }
            else openVaultWithCredential(file, credential, "$deviceId-${MdbxOperationJournal.digest(file.canonicalPath).take(24)}")
        } finally {
            credential.keyFileBytes?.fill(0)
            credential.deviceKeyBytes?.fill(0)
        }
    }

    internal fun restoreArchive(file: File, destination: File, credential: MdbxVaultCredential) {
        MdbxClientModePolicy.requireSupportedFile(appContext, file)
        validateCredential(credential)
        val method = credential.unlockMethod
        val original = uniffi.mdbx_ffi.restoreVaultArchive(
            source = file.absolutePath,
            destination = destination.absolutePath,
            password = if (method.requiresPassword()) normalizePassword(requireNotNull(credential.password)) else null,
            keyMaterial = when (method) {
                MdbxUnlockMethod.MASTER_PASSWORD -> null
                MdbxUnlockMethod.DEVICE_KEY -> credential.deviceKeyBytes
                else -> credential.keyFileBytes
            }
        )
        // The archive's checkpoint covers its original format. Upgrade only the verified copy.
        openVaultWithCredential(destination, credential).use { restored ->
            check(restored.info().vaultId == original.vaultId)
        }
    }

    internal fun openVaultWithCredential(
        file: File,
        credential: MdbxVaultCredential,
        writerId: String = deviceId,
        preserveOriginal: Boolean = false
    ): MdbxVault {
        val format = MdbxClientModePolicy.requireSupportedFile(appContext, file)
        validateCredential(credential)
        // Imports and restores already operate on disposable copies. An installed working
        // copy can contain unpublished edits, so snapshot it under the writer lock first.
        if (preserveOriginal && format != "MDBX-3") {
            externalStorage.preserveBeforeUpgrade(file)
        }
        val password = credential.password?.let(::normalizePassword).orEmpty()
        val keyMaterial = credential.keyFileBytes ?: credential.deviceKeyBytes
        return when (credential.unlockMethod) {
            MdbxUnlockMethod.MASTER_PASSWORD -> openVault(
                path = file.absolutePath,
                password = password,
                deviceId = writerId
            )
            MdbxUnlockMethod.KEY_FILE,
            MdbxUnlockMethod.DEVICE_KEY -> openVaultWithSecurityKey(
                path = file.absolutePath,
                keyMaterial = keyMaterial ?: error("MDBX security key is missing"),
                deviceId = writerId
            )
            MdbxUnlockMethod.MASTER_PASSWORD_AND_KEY_FILE -> openVaultWithPasswordSecurityKey(
                path = file.absolutePath,
                password = password,
                keyMaterial = keyMaterial ?: error("MDBX security key is missing"),
                deviceId = writerId
            )
        }
    }

    private fun credentialForDatabase(database: LocalMdbxDatabase): MdbxVaultCredential {
        val method = database.unlockMethodEnum
        val password = if (method.requiresPassword()) decryptPassword(database) else null
        val keyMaterial = when (method) {
            MdbxUnlockMethod.KEY_FILE,
            MdbxUnlockMethod.MASTER_PASSWORD_AND_KEY_FILE -> readKeyFile(database)
            MdbxUnlockMethod.DEVICE_KEY -> MdbxVaultCrypto.decodeDeviceKey(
                value = database.encryptedPassword,
                decrypt = securityManager::decryptData
            )
            MdbxUnlockMethod.MASTER_PASSWORD -> null
        }
        return MdbxVaultCredential(
            unlockMethod = method,
            password = password,
            keyFileBytes = keyMaterial.takeIf {
                method == MdbxUnlockMethod.KEY_FILE ||
                    method == MdbxUnlockMethod.MASTER_PASSWORD_AND_KEY_FILE
            },
            deviceKeyBytes = keyMaterial.takeIf { method == MdbxUnlockMethod.DEVICE_KEY }
        )
    }

    private fun readKeyFile(database: LocalMdbxDatabase): ByteArray {
        val uriString = database.keyFileUri?.takeIf { it.isNotBlank() }
            ?: throw Mdbx2ErrorMapper.credentialUnavailable(
                IllegalStateException("MDBX key file URI is missing")
            )
        val bytes = appContext.contentResolver.openInputStream(Uri.parse(uriString))?.use { input ->
            input.readMdbxKeyFileBytes(database.keyFileFingerprint)
        } ?: throw Mdbx2ErrorMapper.credentialUnavailable(
            IllegalStateException("MDBX key file cannot be read")
        )
        return bytes
    }

    private fun validateCredential(credential: MdbxVaultCredential) {
        when (credential.unlockMethod) {
            MdbxUnlockMethod.MASTER_PASSWORD -> require(!credential.password.isNullOrEmpty()) {
                "MDBX master password is required"
            }
            MdbxUnlockMethod.KEY_FILE,
            MdbxUnlockMethod.MASTER_PASSWORD_AND_KEY_FILE -> {
                if (credential.unlockMethod == MdbxUnlockMethod.MASTER_PASSWORD_AND_KEY_FILE) {
                    require(!credential.password.isNullOrEmpty()) {
                        "MDBX master password is required"
                    }
                }
                require(credential.keyFileBytes?.isEmpty() == false) {
                    "MDBX key file is required"
                }
            }
            MdbxUnlockMethod.DEVICE_KEY -> require(credential.deviceKeyBytes?.isEmpty() == false) {
                "MDBX device key is required"
            }
        }
    }

    private fun configureRequestedUnlockMethod(
        vault: MdbxVault,
        credential: MdbxVaultCredential
    ) {
        if (credential.unlockMethod == MdbxUnlockMethod.MASTER_PASSWORD) return
        val device = snapshotDeviceContext()
        val passwordMethod = vault.listUnlockMethods()
            .firstOrNull { it.methodType == uniffi.mdbx_ffi.MdbxUnlockMethodType.PASSWORD }
            ?: error("MDBX bootstrap password method is missing")
        when (credential.unlockMethod) {
            MdbxUnlockMethod.KEY_FILE,
            MdbxUnlockMethod.DEVICE_KEY -> vault.setupLocalSecurityKeyUnlockWithDeviceContext(
                keyMaterial = credential.keyFileBytes ?: credential.deviceKeyBytes
                    ?: error("MDBX security key is missing"),
                device = device
            )
            MdbxUnlockMethod.MASTER_PASSWORD_AND_KEY_FILE -> vault.setupPasswordSecurityKeyUnlock(
                password = normalizePassword(credential.password ?: error("MDBX password is missing")),
                keyMaterial = credential.keyFileBytes ?: error("MDBX key file is missing"),
                device = device
            )
            MdbxUnlockMethod.MASTER_PASSWORD -> Unit
        }
        vault.removeUnlockMethod(passwordMethod.methodId, device)
    }

    private fun snapshotDeviceContext(): MdbxDeviceContext = MdbxDeviceContext(
        assurance = MdbxDeviceAssurance.STANDARD,
        secureClipboardAvailable = true,
        screenCaptureProtectionAvailable = true,
        secureTempFilesAvailable = true
    )

    private suspend fun finalizeMutation(database: LocalMdbxDatabase, file: File, localVault: MdbxVault? = null,
        beforeMutation: uniffi.mdbx_ffi.MdbxIncrementalSyncCheckpoint? = null) {
        MdbxSourceLease.active()?.verifySource()
        when (database.sourceTypeEnum) {
            MdbxSourceType.LOCAL_INTERNAL -> databaseDao.updateSyncStatus(
                database.id,
                takagi.ru.monica.data.MdbxSyncStatus.LOCAL_ONLY.name,
                null
            )
            MdbxSourceType.LOCAL_EXTERNAL -> {
                databaseDao.updateSyncStatus(
                    database.id,
                    takagi.ru.monica.data.MdbxSyncStatus.PENDING_UPLOAD.name,
                    null
                )
                if (MdbxPublicationBoundary.mode == MdbxPublicationBoundary.Mode.LOCAL_COMMIT) {
                    if (localVault != null) MdbxExternalPublicationBaselines.observedLocalCommit(
                        MdbxOperationJournal.source(database), localVault.info().vaultId, beforeMutation, localVault.incrementalSyncCheckpoint())
                    runCatching { takagi.ru.monica.workers.MdbxExternalPublishWorker.enqueue(appContext, database.id) }
                } else publishExternal(database, file, localVault, beforeMutation)
            }
            MdbxSourceType.REMOTE_WEBDAV,
            MdbxSourceType.REMOTE_GOOGLE_DRIVE,
            MdbxSourceType.REMOTE_ONEDRIVE -> {
                databaseDao.updateSyncStatus(database.id, MdbxSyncStatus.PENDING_UPLOAD.name, null)
                // Scheduling failure must not turn a committed local edit into a failed save.
                // Startup/unlock recovery scans the durable pending status again.
                runCatching { takagi.ru.monica.workers.MdbxAutoSyncWorker.enqueue(appContext, database.id) }
            }
        }
    }

    private suspend fun publishExternal(database: LocalMdbxDatabase, file: File, localVault: MdbxVault? = null,
        beforeMutation: uniffi.mdbx_ffi.MdbxIncrementalSyncCheckpoint? = null) {
        val source = MdbxOperationJournal.source(database)
        suspend fun verify() {
            check(MdbxOperationJournal.source(requireDatabase(database.id)) == source) { "MDBX source changed; publication recovery retained" }
            MdbxSourceLease.active()?.verifySource()
        }
        verify()
        try {
            val vaultId = localVault?.info()?.vaultId
            // A cached main-file proof never substitutes for reconciling external asset bytes.
            val hasNoExternalAssets = localVault?.listExternalBlobReferences(null, 1u)?.let {
                it.items.isEmpty() && it.nextCursor == null
            } == true
            val included = if (vaultId != null && hasNoExternalAssets)
                MdbxExternalPublicationBaselines.matching(source, vaultId, beforeMutation) else null
            val publication = externalStorage.publishWithMerge(
                database = database,
                workingCopy = file,
                knownIncludedFingerprint = included
            ) { stagedRemote ->
                mergeExternalRevision(
                    database = database,
                    workingCopy = file,
                    stagedRemote = stagedRemote,
                    borrowedLocalVault = localVault
                )
            }
            if (publication.conflictCount > 0) {
                MdbxDiagLogger.append(
                    "[MDBX2][external-merge] publication completed " +
                        "databaseId=${database.id} conflicts=${publication.conflictCount}"
                )
            }
            verify()
            if (localVault != null && vaultId != null) {
                val checkpoint = localVault.incrementalSyncCheckpoint()
                val state = publicationState.confirm(database, vaultId, checkpoint)
                if (hasNoExternalAssets) {
                    MdbxExternalPublicationBaselines.verified(source, vaultId, checkpoint, publication.fingerprint)
                    publicationState.rememberDocument(database, state, checkNotNull(state.confirmed), publication.fingerprint)
                } else MdbxExternalPublicationBaselines.invalidate(source)
            } else MdbxExternalPublicationBaselines.invalidate(source)
            databaseDao.updateSyncSuccess(
                databaseId = database.id,
                status = takagi.ru.monica.data.MdbxSyncStatus.IN_SYNC.name,
                time = System.currentTimeMillis()
            )
        } catch (error: Throwable) {
            MdbxExternalPublicationBaselines.invalidate(source)
            verify()
            databaseDao.updateSyncStatus(
                database.id,
                takagi.ru.monica.data.MdbxSyncStatus.FAILED.name,
                error.message
            )
            throw IllegalStateException(
                "Failed to publish MDBX2 vault to the selected local document",
                error
            )
        }
    }

    private fun mergeExternalRevision(
        database: LocalMdbxDatabase,
        workingCopy: File,
        stagedRemote: File,
        borrowedLocalVault: MdbxVault? = null
    ): Int {
        val localVault = borrowedLocalVault ?: openVaultForDatabase(database, workingCopy)
        var conflictCount = 0
        try {
            val remoteVault = openVaultForDatabase(database, stagedRemote)
            try {
                require(localVault.info().vaultId == remoteVault.info().vaultId) {
                    "External MDBX2 vault identity does not match the local working copy"
                }
                val bundleDirectory = File(appContext.cacheDir, "mdbx2-external-merge")
                    .also { directory ->
                        check(directory.exists() || directory.mkdirs()) {
                            "Cannot create MDBX2 external merge directory"
                        }
                    }
                val bundle = File(bundleDirectory, "${UUID.randomUUID()}.mdbxsync")
                try {
                    remoteVault.exportManualSyncBundle(bundle.absolutePath)
                    val result = localVault.applyManualSyncBundle(bundle.absolutePath)
                    check(result.missingParentCount == 0u) {
                        "External MDBX2 merge contains commits with missing parents"
                    }
                    MdbxDiagLogger.append(
                        "[MDBX2][external-merge] imported " +
                            "databaseId=${database.id} applied=${result.appliedCommits} " +
                            "skipped=${result.skippedCommits} conflicts=${result.conflictCount}"
                    )
                    conflictCount = result.conflictCount.toInt()
                } finally {
                    bundle.delete()
                }
            } finally {
                remoteVault.close()
            }
        } finally {
            if (borrowedLocalVault == null) runCatching { localVault.close() }
        }
        return conflictCount
    }

    private suspend fun requireDatabase(databaseId: Long): LocalMdbxDatabase {
        val database = databaseDao.getDatabaseById(databaseId)
            ?: throw Mdbx2ErrorMapper.databaseNotFound()
        if (database.engineTypeEnum != MdbxEngineType.RUST_MDBX2) {
            throw Mdbx2ErrorMapper.unsupportedSource()
        }
        if (database.sourceTypeEnum !in SUPPORTED_SOURCE_TYPES) {
            throw Mdbx2ErrorMapper.unsupportedSource()
        }
        MdbxClientModePolicy.requireSupported(appContext, database)
        return database
    }

    private fun resolveLocalFile(database: LocalMdbxDatabase): File {
        val rawPath = database.resolvedActiveFilePath().takeIf { it.isNotBlank() }
            ?: throw Mdbx2ErrorMapper.fileMissing()
        return File(rawPath).let { file ->
            if (file.isAbsolute) file else File(appContext.filesDir, rawPath)
        }
    }

    private fun ownedVaultDirectory(): File =
        File(appContext.filesDir, MDBX2_DIRECTORY).canonicalFile

    private fun deleteVaultArtifacts(file: File): Boolean {
        val artifacts = listOf(
            file,
            File("${file.absolutePath}-wal"),
            File("${file.absolutePath}-shm"),
            File("${file.absolutePath}-journal")
        )
        val deletionResults = artifacts.map { artifact ->
            !artifact.exists() || artifact.delete()
        }
        return deletionResults.all { it }
    }

    companion object {
        // All repository instances coordinate with the same retained native readers.
        private val vaultLocks = ConcurrentHashMap<Long, Mutex>()
        private const val PREFERENCES_NAME = "mdbx2_vault_sessions"
        private const val DEVICE_ID_KEY = "device_id"
        private const val MDBX2_DIRECTORY = "mdbx2"
        internal const val ROOT_PROJECT_TITLE = ".monica-root"
        private val SUPPORTED_SOURCE_TYPES = setOf(
            MdbxSourceType.LOCAL_INTERNAL,
            MdbxSourceType.LOCAL_EXTERNAL,
            MdbxSourceType.REMOTE_WEBDAV,
            MdbxSourceType.REMOTE_GOOGLE_DRIVE,
            MdbxSourceType.REMOTE_ONEDRIVE
        )

        internal fun rootProjectId(vaultId: String): String =
            UUID.nameUUIDFromBytes("monica-root:$vaultId".toByteArray(Charsets.UTF_8)).toString()

        internal fun normalizePassword(password: String): String =
            Normalizer.normalize(password, Normalizer.Form.NFC)
    }
}

private fun MdbxUnlockMethod.requiresPassword(): Boolean =
    this == MdbxUnlockMethod.MASTER_PASSWORD ||
        this == MdbxUnlockMethod.MASTER_PASSWORD_AND_KEY_FILE

private fun MdbxTigaMode.toRustMode(): RustTigaMode = when (this) {
    MdbxTigaMode.SKY -> RustTigaMode.SKY
    MdbxTigaMode.MULTI -> RustTigaMode.MULTI
    MdbxTigaMode.POWER -> RustTigaMode.POWER
    MdbxTigaMode.GLITTER -> RustTigaMode.GLITTER
}
