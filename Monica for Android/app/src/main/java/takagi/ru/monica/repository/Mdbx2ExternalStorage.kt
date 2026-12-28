package takagi.ru.monica.repository

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.os.SystemClock.elapsedRealtime
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import takagi.ru.monica.data.LocalMdbxDatabase
import takagi.ru.monica.mdbx.MdbxDiagLogger
import uniffi.mdbx_ffi.createPortableBackup

internal data class Mdbx2ExternalDocument(
    val fileUri: Uri,
    val treeUri: Uri,
    val displayName: String
)

/**
 * Bridges MDBX2's native file requirement with Android document storage.
 *
 * Rust always reads and writes an app-owned working copy. Publication uses a
 * verified portable backup so committed WAL pages are included before the
 * selected SAF document is replaced. External attachment blobs are mirrored
 * into a sibling `<vault-name>.blobs` directory when a persisted tree URI is
 * available.
 */
internal class Mdbx2ExternalStorage(context: Context) {
    private val appContext = context.applicationContext
    private val resolver = appContext.contentResolver

    suspend fun createDocument(
        treeUri: Uri,
        requestedName: String,
        workingCopy: File
    ): Mdbx2ExternalDocument = withContext(Dispatchers.IO) {
        val directory = DocumentFile.fromTreeUri(appContext, treeUri)
            ?: throw IllegalArgumentException("Cannot access selected directory")
        check(directory.canWrite()) { "Selected directory is read-only" }

        val displayName = availableDisplayName(directory, requestedName.asMdbxFileName())
        val target = directory.createFile(MDBX_MIME_TYPE, displayName)
            ?: throw IllegalStateException("Failed to create external MDBX2 file")
        try {
            publishMainFile(target.uri, workingCopy)
            mirrorLocalSidecar(
                source = sidecarFor(workingCopy),
                targetDirectory = directory,
                sidecarName = "${target.name ?: displayName}$SIDECAR_SUFFIX"
            )
        } catch (error: Throwable) {
            runCatching { target.delete() }
            runCatching { directory.findFile("$displayName$SIDECAR_SUFFIX")?.delete() }
            throw error
        }
        Mdbx2ExternalDocument(
            fileUri = target.uri,
            treeUri = treeUri,
            displayName = target.name ?: displayName
        )
    }

    suspend fun publish(database: LocalMdbxDatabase, workingCopy: File) =
        withContext(Dispatchers.IO) {
            require(workingCopy.isFile) {
                "MDBX2 working copy is missing: ${workingCopy.absolutePath}"
            }
            val targetUri = Uri.parse(database.filePath)
            withTargetLease(targetUri) {
                publishLocked(database, targetUri, workingCopy)
            }
        }

    /**
     * Merge the current external revision into the local working copy before
     * publishing.  The target document remains locked for the complete
     * read/merge/write/verify sequence so two Monica processes cannot both
     * publish a stale snapshot.
     */
    suspend fun publishWithMerge(
        database: LocalMdbxDatabase,
        workingCopy: File,
        knownIncludedFingerprint: StreamFingerprint? = null,
        isPortableSnapshot: Boolean = false,
        beforeMerge: suspend () -> Unit = {},
        prepareUpload: suspend (File, StreamFingerprint) -> File = { file, _ -> file },
        mergeRemote: suspend (File) -> Int
    ): Mdbx2ExternalPublishResult = withContext(Dispatchers.IO) {
        require(workingCopy.isFile) {
            "MDBX2 working copy is missing: ${workingCopy.absolutePath}"
        }
        val targetUri = Uri.parse(database.filePath)
        withTargetLease(targetUri) {
            var mergedRemote = false
            var conflictCount = 0
            repeat(MAX_EXTERNAL_MERGE_ATTEMPTS) { attempt ->
                val staged = File(
                    workingCopy.parentFile,
                    ".mdbx2-external-merge-${UUID.randomUUID()}.mdbx"
                )
                try {
                    // With no baseline, the copy below already fingerprints the provider bytes.
                    val observed = knownIncludedFingerprint?.let { fingerprintUri(targetUri) }
                    val stagedFingerprint = if (observed == null || !knownIncludedFingerprint.sameAs(observed)) {
                        val copied = copyDocumentAndFingerprint(targetUri, staged,
                            database.externalTreeUri?.takeIf(String::isNotBlank)?.let(Uri::parse))
                        if (!fingerprintUri(targetUri).sameAs(copied)) return@repeat
                        beforeMerge()
                        mergeSidecarIntoWorkingCopy(staged, workingCopy)
                        conflictCount += mergeRemote(staged)
                        mergedRemote = true
                        copied
                    } else observed

                    val beforePublish = fingerprintUri(targetUri)
                    if (!beforePublish.sameAs(stagedFingerprint)) {
                        MdbxDiagLogger.append(
                            "[MDBX2][external-merge] target changed before publish " +
                                "attempt=${attempt + 1}"
                        )
                        return@repeat
                    }
                    val published = publishLocked(database, targetUri, workingCopy,
                        useSnapshot = isPortableSnapshot && !mergedRemote) { material ->
                        prepareUpload(material, beforePublish)
                    }
                    return@withTargetLease Mdbx2ExternalPublishResult(
                        mergedRemote = mergedRemote,
                        conflictCount = conflictCount,
                        fingerprint = published
                    )
                } finally {
                    staged.delete()
                    sidecarFor(staged).deleteRecursively()
                }
            }
            throw IOException(
                "External MDBX2 file changed during merge; publication was aborted"
            )
        }
    }

    internal fun preserveBeforeUpgrade(file: File) {
        val plan = uniffi.mdbx_ffi.inspectVaultMigration(file.absolutePath)
        check(plan.initialized && plan.requiresUpgrade && !plan.unknownCriticalExtensions)
        val directory = File(appContext.noBackupFilesDir, "mdbx-pre-upgrade")
        check(directory.isDirectory || directory.mkdirs())
        val temporary = File(directory, "${UUID.randomUUID()}.part")
        try {
            // The native online backup includes committed WAL pages and verifies integrity
            // and vault identity before returning. Keep a separate copy of encrypted blobs.
            val copy = createPortableBackup(file.absolutePath, temporary.absolutePath)
            check(copy.formatVersion == plan.formatVersion && copy.fileSizeBytes == temporary.length().toULong())
            val digest = temporary.inputStream().buffered().use(::sha256)
            val hash = digest.joinToString("") { "%02x".format(it) }
            val recovery = File(directory, "$hash.mdbx")
            if (recovery.exists()) {
                check(recovery.inputStream().buffered().use(::sha256).contentEquals(digest))
            } else {
                java.nio.file.Files.move(temporary.toPath(), recovery.toPath())
            }
            mergeSidecarIntoWorkingCopy(file, recovery)
        } finally {
            temporary.delete()
        }
    }

    internal fun mergeSidecarIntoWorkingCopy(sourceFile: File, targetFile: File) {
        val source = sidecarFor(sourceFile)
        if (!source.isDirectory) return
        val target = sidecarFor(targetFile)
        check(target.exists() || target.mkdirs()) {
            "Cannot create MDBX2 local attachment directory"
        }
        mergeLocalDirectory(source, target)
    }

    /** A lost response may be retried only against the exact previous bytes or the verified uploaded bytes. */
    suspend fun publishPrepared(database: LocalMdbxDatabase, material: File, sidecarSource: File,
        previousTarget: String, authorize: () -> Unit): StreamFingerprint = withContext(Dispatchers.IO) {
        val uri = Uri.parse(database.filePath)
        withTargetLease(uri) {
            val expected = material.inputStream().buffered().use(::fingerprint)
            val observed = fingerprintUri(uri)
            authorize()
            if (!observed.sameAs(expected)) {
                check(fingerprintKey(observed) == previousTarget) {
                    "External publication is uncertain or changed; both local recovery copies were retained"
                }
                resolver.openOutputStream(uri, "rwt")?.use { output ->
                    material.inputStream().buffered().use { it.copyTo(output) }
                } ?: error("Cannot open publication target")
                check(fingerprintUri(uri).sameAs(expected)) { "External publication verification failed" }
            }
            database.externalTreeUri?.takeIf(String::isNotBlank)?.let { tree ->
                val directory = checkNotNull(DocumentFile.fromTreeUri(appContext, Uri.parse(tree)))
                val name = queryDisplayName(uri) ?: database.name.asMdbxFileName()
                mirrorLocalSidecar(sidecarFor(sidecarSource), directory, "$name$SIDECAR_SUFFIX")
            }
            authorize()
            expected
        }
    }

    internal fun fingerprintKey(value: StreamFingerprint): String =
        "${value.length}:" + value.digest.joinToString("") { "%02x".format(it) }

    suspend fun copyDocumentToOwnedFile(
        sourceUri: Uri,
        targetFile: File,
        sourceTreeUri: Uri? = null
    ) { copyDocumentAndFingerprint(sourceUri, targetFile, sourceTreeUri) }

    private suspend fun copyDocumentAndFingerprint(sourceUri: Uri, targetFile: File,
        sourceTreeUri: Uri?): StreamFingerprint = withContext(Dispatchers.IO) {
        check(!targetFile.exists()) { "MDBX2 import target already exists" }
        targetFile.parentFile?.let { parent ->
            check(parent.exists() || parent.mkdirs()) {
                "Cannot create MDBX2 working-copy directory"
            }
        }
        try {
            val copied = resolver.openInputStream(sourceUri)?.use { input ->
                targetFile.outputStream().buffered().use { output -> copyFingerprint(input, output) }
            } ?: throw IllegalArgumentException("Unable to read selected MDBX2 file")
            check(targetFile.isFile && targetFile.length() > 0L) {
                "Selected MDBX2 file is empty"
            }
            sourceTreeUri?.let { treeUri ->
                val directory = DocumentFile.fromTreeUri(appContext, treeUri)
                    ?: throw IllegalArgumentException("Cannot access selected MDBX2 directory")
                val sourceName = queryDisplayName(sourceUri)
                    ?: throw IllegalArgumentException("Cannot determine selected MDBX2 file name")
                findSidecar(directory, "$sourceName$SIDECAR_SUFFIX")
                    ?.takeIf(DocumentFile::isDirectory)
                    ?.let { sourceSidecar ->
                        copyDocumentDirectoryToFile(sourceSidecar, sidecarFor(targetFile))
                    }
            }
            copied
        } catch (error: Throwable) {
            runCatching { targetFile.delete() }
            runCatching { sidecarFor(targetFile).deleteRecursively() }
            throw error
        }
    }

    suspend fun replaceWorkingCopyFromDocument(
        sourceUri: Uri,
        sourceTreeUri: Uri?,
        workingCopy: File,
        validate: (File) -> Unit
    ) = withContext(Dispatchers.IO) {
        val staged = File(
            workingCopy.parentFile,
            ".${workingCopy.nameWithoutExtension}-${UUID.randomUUID()}.mdbx"
        )
        copyDocumentToOwnedFile(sourceUri, staged, sourceTreeUri)
        try {
            validate(staged)
            replaceFile(staged, workingCopy)
            val stagedSidecar = sidecarFor(staged)
            if (stagedSidecar.exists()) {
                val targetSidecar = sidecarFor(workingCopy)
                targetSidecar.deleteRecursively()
                check(stagedSidecar.renameTo(targetSidecar)) {
                    "Unable to activate refreshed MDBX2 attachment directory"
                }
            } else {
                // A source without a sidecar is authoritative.  Do not leave
                // stale local attachment blobs from an older revision attached
                // to the newly refreshed vault.
                sidecarFor(workingCopy).deleteRecursively()
            }
        } finally {
            staged.delete()
            sidecarFor(staged).deleteRecursively()
        }
    }

    suspend fun deleteCreatedDocument(document: Mdbx2ExternalDocument) =
        withContext(Dispatchers.IO) {
            runCatching { DocumentFile.fromSingleUri(appContext, document.fileUri)?.delete() }
            runCatching {
                DocumentFile.fromTreeUri(appContext, document.treeUri)
                    ?.findFile("${document.displayName}$SIDECAR_SUFFIX")
                    ?.delete()
            }
        }

    private suspend fun publishLocked(
        database: LocalMdbxDatabase,
        targetUri: Uri,
        workingCopy: File,
        useSnapshot: Boolean = false,
        prepareUpload: suspend (File) -> File = { it }
    ): StreamFingerprint {
        // createBackup already produced a verified, WAL-inclusive portable database.
        // Live vaults and any snapshot opened for merging still need a fresh backup.
        val published = if (useSnapshot) {
            writeAndVerify(targetUri, prepareUpload(workingCopy))
        } else publishMainFile(targetUri, workingCopy, prepareUpload)
        database.externalTreeUri
            ?.takeIf(String::isNotBlank)
            ?.let(Uri::parse)
            ?.let { treeUri ->
                val directory = DocumentFile.fromTreeUri(appContext, treeUri)
                    ?: throw IllegalStateException("External MDBX2 directory permission is unavailable")
                val targetName = queryDisplayName(targetUri)
                    ?: database.name.asMdbxFileName()
                mirrorLocalSidecar(
                    source = sidecarFor(workingCopy),
                    targetDirectory = directory,
                    sidecarName = "$targetName$SIDECAR_SUFFIX"
                )
            }
        return published
    }

    private suspend fun <T> withTargetLease(
        targetUri: Uri,
        block: suspend () -> T
    ): T {
        var lastError: Throwable? = null
        for (attempt in 0 until LEASE_ATTEMPTS) {
            // Failure to open is not file-lock contention. Let the durable publication
            // retry later instead of hammering an unavailable/denying provider for 30s.
            val descriptor = resolver.openFileDescriptor(targetUri, "rw")
                ?: throw IOException("Cannot open external MDBX2 file for locking")
            val stream = runCatching {
                ParcelFileDescriptor.AutoCloseOutputStream(descriptor)
            }.getOrElse { error ->
                descriptor.close()
                lastError = error
                null
            }
            if (stream != null) {
                try {
                    val lock = try {
                        stream.channel.tryLock()
                    } catch (error: OverlappingFileLockException) {
                        lastError = error
                        null
                    } catch (error: IOException) {
                        lastError = error
                        null
                    } catch (error: RuntimeException) {
                        lastError = error
                        null
                    }
                    if (lock != null) {
                        try {
                            return block()
                        } finally {
                            releaseLock(lock)
                        }
                    } else if (lastError == null) {
                        lastError = IOException("External MDBX2 file lease is held")
                    }
                } finally {
                    runCatching { stream.close() }
                }
            }
            if (attempt + 1 < LEASE_ATTEMPTS) delay(LEASE_RETRY_DELAY_MS)
        }
        throw IllegalStateException(
            "External MDBX2 provider does not support a safe concurrent write lease",
            lastError
        )
    }

    private fun releaseLock(lock: FileLock) {
        runCatching { lock.release() }
    }

    private fun mergeLocalDirectory(source: File, target: File) {
        checkNotNull(source.listFiles()).forEach { child ->
            val name = child.name.takeIf { it.isNotBlank() }
                ?: throw IllegalArgumentException("MDBX2 sidecar contains an unnamed item")
            val targetChild = File(target, name)
            check(targetChild.canonicalPath.startsWith(target.canonicalPath + File.separator)) {
                "MDBX2 sidecar contains an invalid path"
            }
            if (child.isDirectory) {
                check(targetChild.exists() || targetChild.mkdirs()) {
                    "Cannot create MDBX2 local attachment directory"
                }
                check(targetChild.isDirectory) {
                    "MDBX2 sidecar path conflicts with a directory"
                }
                mergeLocalDirectory(child, targetChild)
            } else {
                if (targetChild.exists()) {
                    check(targetChild.isFile) {
                        "MDBX2 sidecar path conflicts with a file"
                    }
                    val sourceFingerprint = child.inputStream().buffered().use(::fingerprint)
                    val targetFingerprint = targetChild.inputStream().buffered().use(::fingerprint)
                    check(sourceFingerprint.sameAs(targetFingerprint)) {
                        "MDBX2 sidecar contains conflicting Blob bytes: $name"
                    }
                } else {
                    val temporary = File(target, ".${name}.${UUID.randomUUID()}.tmp")
                    try {
                        child.inputStream().buffered().use { input ->
                            temporary.outputStream().buffered().use { output -> input.copyTo(output) }
                        }
                        val sourceFingerprint = child.inputStream().buffered().use(::fingerprint)
                        val temporaryFingerprint = temporary.inputStream().buffered().use(::fingerprint)
                        check(sourceFingerprint.sameAs(temporaryFingerprint)) {
                            "MDBX2 sidecar Blob copy verification failed: $name"
                        }
                        check(temporary.renameTo(targetChild)) {
                            "Cannot activate MDBX2 local attachment Blob: $name"
                        }
                    } finally {
                        temporary.delete()
                    }
                }
            }
        }
    }

    internal fun fingerprintUri(uri: Uri): StreamFingerprint =
        resolver.openInputStream(uri)?.buffered()?.use(::fingerprint)
            ?: throw IllegalStateException("Cannot read external MDBX2 file")

    private suspend fun publishMainFile(targetUri: Uri, workingCopy: File,
        prepareUpload: suspend (File) -> File = { it }): StreamFingerprint {
        val backupDirectory = File(appContext.cacheDir, "mdbx2-external-publish").also { directory ->
            check(directory.exists() || directory.mkdirs()) {
                "Cannot create MDBX2 publication directory"
            }
        }
        val portableBackup = File(backupDirectory, "${UUID.randomUUID()}.mdbx")
        try {
            createPortableBackup(
                sourcePath = workingCopy.absolutePath,
                destination = portableBackup.absolutePath
            )
            return writeAndVerify(targetUri, prepareUpload(portableBackup))
        } finally {
            portableBackup.delete()
        }
    }

    private fun writeAndVerify(targetUri: Uri, portableBackup: File): StreamFingerprint {
        val start = elapsedRealtime()
        val expected = resolver.openOutputStream(targetUri, "rwt")?.use { output ->
            portableBackup.inputStream().buffered().use { input -> copyFingerprint(input, output) }
                .also { output.flush() }
        } ?: throw IllegalStateException("Cannot open external MDBX2 file for writing")
        val written = elapsedRealtime()
        val verified = verifyPublishedMainFile(targetUri, expected)
        MdbxDiagLogger.append("[MDBX2][external-file] at=${System.currentTimeMillis()} " +
            "writeMs=${written - start} verifyMs=${elapsedRealtime() - written}")
        return verified
    }

    // DocumentFile.findFile queries each sibling's name separately. Request the names
    // in one directory query, then resolve just the matching child as a writable tree node.
    private fun findSidecar(directory: DocumentFile, name: String): DocumentFile? {
        val parent = directory.uri
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(parent, DocumentsContract.getDocumentId(parent))
        val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME)
        val listing = try {
            resolver.query(children, columns, null, null, null)
        } catch (_: IllegalArgumentException) {
            return directory.findFile(name)
        } catch (_: UnsupportedOperationException) {
            return directory.findFile(name)
        } ?: throw IOException("External MDBX2 directory is unavailable")
        // Some providers only support the ID projection. Close the cursor before falling back.
        val match = listing.use { cursor ->
            val idColumn = cursor.getColumnIndex(Document.COLUMN_DOCUMENT_ID)
            val nameColumn = cursor.getColumnIndex(Document.COLUMN_DISPLAY_NAME)
            if (cursor.extras.getBoolean(DocumentsContract.EXTRA_LOADING) ||
                cursor.extras.getString(DocumentsContract.EXTRA_ERROR) != null) {
                throw IOException("External MDBX2 directory listing is incomplete")
            }
            if (idColumn < 0 || nameColumn < 0) return@use null
            var id: String? = null
            while (cursor.moveToNext()) {
                if (cursor.isNull(nameColumn)) return@use null
                if (cursor.getString(nameColumn) == name) {
                    check(id == null) { "Ambiguous external MDBX2 sidecar" }
                    id = checkNotNull(cursor.getString(idColumn))
                }
            }
            id ?: return null
        } ?: return directory.findFile(name)
        val uri = DocumentsContract.buildDocumentUriUsingTree(parent, match)
        return directory.listFiles().singleOrNull { it.uri == uri }?.takeIf { it.name == name }
            ?: throw IOException("External MDBX2 sidecar changed during lookup")
    }

    private fun mirrorLocalSidecar(
        source: File,
        targetDirectory: DocumentFile,
        sidecarName: String
    ) {
        val existing = findSidecar(targetDirectory, sidecarName)
        if (!source.isDirectory || source.listFiles().isNullOrEmpty()) {
            existing?.delete()
            return
        }
        val target = when {
            existing == null -> targetDirectory.createDirectory(sidecarName)
            existing.isDirectory -> existing
            else -> {
                check(existing.delete()) { "Cannot replace external MDBX2 sidecar" }
                targetDirectory.createDirectory(sidecarName)
            }
        } ?: throw IllegalStateException("Cannot create external MDBX2 sidecar")
        mirrorLocalDirectory(source, target)
    }

    private fun mirrorLocalDirectory(source: File, target: DocumentFile) {
        val localChildren = source.listFiles().orEmpty().associateBy(File::getName)
        val existing = mutableMapOf<String, DocumentFile>()
        target.listFiles().forEach { remote ->
            val name = checkNotNull(remote.name) { "Unnamed external MDBX2 blob" }
            if (name !in localChildren) {
                check(remote.delete()) { "Cannot remove stale external MDBX2 blob" }
            } else {
                check(existing.put(name, remote) == null) { "Ambiguous external MDBX2 blob" }
            }
        }
        localChildren.values.forEach { local ->
            val current = existing[local.name]
            if (local.isDirectory) {
                val child = when {
                    current == null -> target.createDirectory(local.name)
                    current.isDirectory -> current
                    else -> {
                        check(current.delete()) { "Cannot replace external MDBX2 blob directory" }
                        target.createDirectory(local.name)
                    }
                } ?: throw IllegalStateException("Cannot create external MDBX2 blob directory")
                mirrorLocalDirectory(local, child)
            } else {
                val child = when {
                    current == null -> target.createFile(BLOB_MIME_TYPE, local.name)
                    current.isFile -> current
                    else -> {
                        check(current.delete()) { "Cannot replace external MDBX2 blob file" }
                        target.createFile(BLOB_MIME_TYPE, local.name)
                    }
                } ?: throw IllegalStateException("Cannot create external MDBX2 blob file")
                copyAndVerify(local, child.uri)
            }
        }
    }

    private fun copyDocumentDirectoryToFile(source: DocumentFile, target: File) {
        check(target.exists() || target.mkdirs()) { "Cannot create MDBX2 sidecar working copy" }
        source.listFiles().forEach { child ->
            val name = child.name?.takeIf { it.isNotBlank() }
                ?: throw IllegalArgumentException("External MDBX2 sidecar contains an unnamed item")
            val local = File(target, name)
            check(local.canonicalPath.startsWith(target.canonicalPath + File.separator)) {
                "External MDBX2 sidecar contains an invalid path"
            }
            when {
                child.isDirectory -> copyDocumentDirectoryToFile(child, local)
                child.isFile -> resolver.openInputStream(child.uri)?.use { input ->
                    local.outputStream().buffered().use { output -> input.copyTo(output) }
                } ?: throw IllegalArgumentException("Cannot read external MDBX2 blob")
            }
        }
    }

    private fun copyAndVerify(source: File, targetUri: Uri) {
        val expectedDigest = source.inputStream().buffered().use(::sha256)
        resolver.openOutputStream(targetUri, "rwt")?.use { output ->
            source.inputStream().buffered().use { input -> input.copyTo(output) }
        } ?: throw IllegalStateException("Cannot write external MDBX2 blob")
        val actualDigest = resolver.openInputStream(targetUri)?.buffered()?.use(::sha256)
            ?: throw IllegalStateException("Cannot verify external MDBX2 blob")
        check(MessageDigest.isEqual(expectedDigest, actualDigest)) {
            "External MDBX2 blob digest verification failed"
        }
    }

    private fun verifyPublishedMainFile(targetUri: Uri, expected: StreamFingerprint): StreamFingerprint {
        var actual: StreamFingerprint? = null
        var readFailure: Throwable? = null
        for (attempt in 0 until PUBLISH_VERIFY_ATTEMPTS) {
            val result = runCatching {
                resolver.openInputStream(targetUri)?.buffered()?.use(::fingerprint)
                    ?: throw IllegalStateException("Cannot verify external MDBX2 file")
            }
            actual = result.getOrNull()
            readFailure = result.exceptionOrNull()
            val verified = actual?.let { value ->
                value.length == expected.length &&
                    MessageDigest.isEqual(expected.digest, value.digest)
            } == true
            if (verified) return checkNotNull(actual)

            MdbxDiagLogger.append(
                "[MDBX2][external-publish] verifyAttempt=${attempt + 1} " +
                    "expectedBytes=${expected.length} actualBytes=${actual?.length ?: -1L} " +
                    "readable=${readFailure == null}"
            )
            if (attempt < PUBLISH_VERIFY_DELAYS_MS.size) {
                try {
                    Thread.sleep(PUBLISH_VERIFY_DELAYS_MS[attempt])
                } catch (interrupted: InterruptedException) {
                    Thread.currentThread().interrupt()
                    break
                }
            }
        }

        readFailure?.let { error ->
            throw IllegalStateException("Cannot verify external MDBX2 file", error)
        }
        val finalActual = checkNotNull(actual) { "Cannot verify external MDBX2 file" }
        check(finalActual.length == expected.length) {
            "External MDBX2 file length verification failed: " +
                "expected=${expected.length}, actual=${finalActual.length}"
        }
        check(MessageDigest.isEqual(expected.digest, finalActual.digest)) {
            "External MDBX2 file digest verification failed"
        }
        return finalActual
    }

    private fun replaceFile(staged: File, target: File) {
        listOf(File("${target.absolutePath}-wal"), File("${target.absolutePath}-shm")).forEach(File::delete)
        val backup = File(target.parentFile, ".${target.name}.${UUID.randomUUID()}.bak")
        if (target.exists()) {
            check(target.renameTo(backup)) { "Unable to stage current MDBX2 working copy" }
        }
        try {
            check(staged.renameTo(target)) { "Unable to activate refreshed MDBX2 working copy" }
            backup.delete()
        } catch (error: Throwable) {
            if (!target.exists() && backup.exists()) backup.renameTo(target)
            throw error
        }
    }

    private fun availableDisplayName(directory: DocumentFile, requestedName: String): String {
        if (directory.findFile(requestedName) == null) return requestedName
        val base = requestedName.removeSuffix(".mdbx")
        var index = 2
        while (true) {
            val candidate = "$base ($index).mdbx"
            if (directory.findFile(candidate) == null) return candidate
            index += 1
        }
    }

    private fun queryDisplayName(uri: Uri): String? =
        resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
            }

    private fun fingerprint(input: InputStream): StreamFingerprint = copyFingerprint(input, null)

    private fun copyFingerprint(input: InputStream, output: java.io.OutputStream?): StreamFingerprint {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(COPY_BUFFER_BYTES)
        var length = 0L
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
            output?.write(buffer, 0, count)
            length += count
        }
        return StreamFingerprint(length = length, digest = digest.digest())
    }

    private fun sha256(input: InputStream): ByteArray = fingerprint(input).digest

    private fun sidecarFor(file: File): File = File("${file.absolutePath}$SIDECAR_SUFFIX")

    private fun String.asMdbxFileName(): String =
        trim().ifBlank { "Monica" }.let { value ->
            if (value.endsWith(".mdbx", ignoreCase = true)) value else "$value.mdbx"
        }

    companion object {
        private const val MDBX_MIME_TYPE = "application/octet-stream"
        private const val BLOB_MIME_TYPE = "application/octet-stream"
        private const val SIDECAR_SUFFIX = ".blobs"
        private const val COPY_BUFFER_BYTES = 128 * 1024
        private const val PUBLISH_VERIFY_ATTEMPTS = 3
        private val PUBLISH_VERIFY_DELAYS_MS = longArrayOf(40L, 120L)
        private const val MAX_EXTERNAL_MERGE_ATTEMPTS = 3
        private const val LEASE_ATTEMPTS = 300
        private const val LEASE_RETRY_DELAY_MS = 100L
    }
}

internal data class Mdbx2ExternalPublishResult(
    val mergedRemote: Boolean,
    val conflictCount: Int,
    val fingerprint: StreamFingerprint
)

internal data class StreamFingerprint(
    val length: Long,
    val digest: ByteArray
) {
    fun sameAs(other: StreamFingerprint): Boolean =
        length == other.length && MessageDigest.isEqual(digest, other.digest)
}
