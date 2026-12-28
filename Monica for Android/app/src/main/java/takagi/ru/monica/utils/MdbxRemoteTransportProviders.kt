package takagi.ru.monica.utils

import android.content.Context
import java.io.File
import takagi.ru.monica.webdav.WebDavErrorClassifier
import takagi.ru.monica.webdav.WebDavErrorKind
import takagi.ru.monica.webdav.MdbxWebDavRetry
import takagi.ru.monica.webdav.WebDavGateway

class WebDavMdbxRemoteTransport internal constructor(
    serverUrl: String,
    username: String,
    password: String,
    strings: StringResolver
) : MdbxRemoteTransport {
    override val parallelDirectoryReads = true
    private val authority = takagi.ru.monica.webdav.WebDavUrlBuilder.authorityOf(serverUrl)

    private companion object {
        // Remember only an unavailable capability. Never reuse a previous directory listing.
        @Volatile var unavailableTree: Pair<String, Long>? = null
    }

    override suspend fun listStreamTree(streamsRoot: String): List<String>? {
        val prior = unavailableTree
        if (prior?.first == authority && android.os.SystemClock.elapsedRealtime() < prior.second) return null
        val files = retry.run(recheckAfterDisconnect = true) { source.listStreamTree(streamsRoot) }
        if (files == null) unavailableTree = authority to (android.os.SystemClock.elapsedRealtime() + 300_000L)
        return files
    }

    override suspend fun openStreamDirectories(streamsRoot: String): List<MdbxRemoteObject>? =
        try {
            retry.run(recheckAfterDisconnect = true) { source.listDirectory(streamsRoot) }
                .map(FileSourceEntry::toRemoteObject)
        } catch (error: Exception) {
            if (WebDavErrorClassifier.classify(error).kind != WebDavErrorKind.NotFound) throw error
            testConnection()
            null
        }

    private val retry = MdbxWebDavRetry(WebDavGateway.retryScope(serverUrl, username))
    private val source = WebDavMdbxFileSource(serverUrl, username, password, strings, metadataRetry = retry)

    override suspend fun testConnection() {
        retry.run(recheckAfterDisconnect = true) { source.testConnection().getOrThrow() }
    }

    override suspend fun stat(path: String): MdbxRemoteObject? =
        retry.run(recheckAfterDisconnect = true) { source.statPath(MdbxRemoteSyncPaths.normalizePath(path))?.toRemoteObject() }

    override suspend fun list(path: String?): List<MdbxRemoteObject> =
        try {
            retry.run(recheckAfterDisconnect = true) { source.listDirectory(path?.let(MdbxRemoteSyncPaths::normalizePath)) }
        } catch (error: Throwable) {
            if (WebDavErrorClassifier.classify(error).kind == WebDavErrorKind.NotFound) {
                emptyList()
            } else {
                throw error
            }
        }
            .map(FileSourceEntry::toRemoteObject)

    override suspend fun ensureDirectory(path: String) {
        retry.run(recheckAfterDisconnect = true) { source.ensureDirectoryPath(MdbxRemoteSyncPaths.normalizePath(path)) }
    }

    override suspend fun readTo(path: String, destination: File) {
        retry.run(recheckAfterDisconnect = true) { source.readFileTo(MdbxRemoteSyncPaths.normalizePath(path), destination) }
    }

    override suspend fun writeFrom(
        path: String,
        source: File,
        mode: MdbxRemoteWriteMode,
        expectedVersion: String?
    ): MdbxRemoteObject = retry.run { this.source
        .writeFileFrom(MdbxRemoteSyncPaths.normalizePath(path), source, mode, expectedVersion)
        .toRemoteObject()
    }
}

class OneDriveMdbxRemoteTransport(
    context: Context,
    accountId: String
) : MdbxRemoteTransport {
    private val source = OneDriveMdbxFileSource(context.applicationContext, accountId)

    override val parallelDirectoryReads = true

    override suspend fun openStreamDirectories(streamsRoot: String): List<MdbxRemoteObject> {
        // A successful paginated list also proves connectivity. Distinguish a missing
        // streams directory from a missing drive before attempting publication.
        return try {
            source.listDirectoryAll(streamsRoot).map(FileSourceEntry::toRemoteObject)
        } catch (error: OneDriveHttpException) {
            if (error.statusCode != 404) throw error
            testConnection()
            emptyList()
        }
    }

    override suspend fun testConnection() {
        source.testConnection().getOrThrow()
    }

    override suspend fun stat(path: String): MdbxRemoteObject? =
        source.statPath(MdbxRemoteSyncPaths.normalizePath(path))?.let { stat ->
            MdbxRemoteObject(
                path = MdbxRemoteSyncPaths.normalizePath(path),
                isDirectory = stat.isDirectory,
                sizeBytes = stat.sizeBytes,
                versionToken = stat.versionToken ?: stat.etag,
                lastModified = stat.lastModified
            )
        }

    override suspend fun list(path: String?): List<MdbxRemoteObject> =
        try {
            source.listDirectoryAll(path?.let(MdbxRemoteSyncPaths::normalizePath))
        } catch (error: Throwable) {
            if (error is OneDriveHttpException && error.statusCode == 404) {
                emptyList()
            } else {
                throw error
            }
        }
            .map(FileSourceEntry::toRemoteObject)

    override suspend fun ensureDirectory(path: String) {
        source.ensureDirectoryPath(MdbxRemoteSyncPaths.normalizePath(path))
    }

    override suspend fun readTo(path: String, destination: File) {
        source.readFileTo(MdbxRemoteSyncPaths.normalizePath(path), destination)
    }

    override suspend fun writeFrom(
        path: String,
        source: File,
        mode: MdbxRemoteWriteMode,
        expectedVersion: String?
    ): MdbxRemoteObject {
        val result = this.source.writeFileFrom(
            MdbxRemoteSyncPaths.normalizePath(path),
            source,
            mode,
            expectedVersion
        )
        return MdbxRemoteObject(
            path = MdbxRemoteSyncPaths.normalizePath(path),
            isDirectory = false,
            sizeBytes = source.length(),
            versionToken = result.versionToken ?: result.etag,
            lastModified = result.lastModified
        )
    }
}

private fun FileSourceEntry.toRemoteObject(): MdbxRemoteObject = MdbxRemoteObject(
    path = path,
    isDirectory = isDirectory,
    sizeBytes = sizeBytes,
    versionToken = versionToken,
    lastModified = lastModified
)
