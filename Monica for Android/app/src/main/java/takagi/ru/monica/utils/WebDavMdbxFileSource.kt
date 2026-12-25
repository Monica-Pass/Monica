package takagi.ru.monica.utils

import takagi.ru.monica.keepass.KeePassSourceChangedException

import takagi.ru.monica.R
import takagi.ru.monica.webdav.WebDavUrlBuilder

import com.thegrizzlylabs.sardineandroid.DavResource
import com.thegrizzlylabs.sardineandroid.impl.OkHttpSardine
import com.thegrizzlylabs.sardineandroid.impl.SardineException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import takagi.ru.monica.webdav.WebDavCredentials
import takagi.ru.monica.webdav.WebDavGateway
import takagi.ru.monica.webdav.WebDavErrorClassifier
import takagi.ru.monica.webdav.WebDavErrorKind
import takagi.ru.monica.webdav.WebDavMdbxObjectTransfer
import takagi.ru.monica.webdav.MdbxWebDavRetry
import takagi.ru.monica.webdav.WebDavPreconditionException
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.TimeUnit

class WebDavMdbxFileSource internal constructor(
    private val serverUrl: String,
    private val username: String,
    private val password: String,
    private val strings: StringResolver,
    private val metadataRetry: MdbxWebDavRetry = MdbxWebDavRetry(WebDavGateway.retryScope(serverUrl, username))
) : MdbxFileSource {

    private val normalizedServerUrl = serverUrl.trim().trimEnd('/')
    private val credentials = WebDavCredentials(username, password)
    private val httpClient by lazy { WebDavGateway.buildHttpClient(credentials, normalizedServerUrl) }
    private val sardine: OkHttpSardine by lazy { OkHttpSardine(httpClient) }
    // Populated sync directories can take longer to list than the gateway's connection probe.
    // The transport owns retries: after a lost MKCOL response it checks the directory first.
    private val directories by lazy {
        OkHttpSardine(httpClient.newBuilder()
            .readTimeout(30, TimeUnit.SECONDS)
            .callTimeout(45, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build())
    }
    private val objectTransfer by lazy { WebDavMdbxObjectTransfer(httpClient) }
    // One source lives for one sync transport. Segment/blob uploads share these parents.
    private val verifiedDirectories = mutableSetOf<String>()
    private var listedStreamsRoot: String? = null

    internal suspend fun listStreamTree(root: String): List<String>? {
        synchronized(verifiedDirectories) {
            verifiedDirectories.clear()
            listedStreamsRoot = null
        }
        val url = WebDavKeePassFileSource.buildRemoteUrl(normalizedServerUrl, root)
        val tree = takagi.ru.monica.webdav.MdbxStreamTree.read(httpClient, url) ?: return null
        // A server silently treating infinity as Depth: 0 also returns just the root.
        // Confirm an empty tree before accepting it, even on the first peer pull.
        if (tree.directories.isEmpty() && listDirectory(root).isNotEmpty()) return null
        synchronized(verifiedDirectories) {
            listedStreamsRoot = root
            verifiedDirectories.add(root)
            tree.directories.forEach { verifiedDirectories.add("$root/$it") }
        }
        return tree.files
    }

    override suspend fun testConnection(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            sardine.list(normalizedServerUrl, 0)
            Unit
        }.recoverCatching { error ->
            val failure = takagi.ru.monica.webdav.WebDavErrorClassifier.classify(error)
            if (failure.kind != takagi.ru.monica.webdav.WebDavErrorKind.RateLimited) throw error
            val wait = failure.retryAfterMillis ?: takagi.ru.monica.webdav.WebDavBackoffState.suggestedWaitMillis(
                WebDavGateway.retryScope(serverUrl, username)
            )
            val message = if (wait > 0) strings.get(R.string.webdav_error_rate_limited, (wait - 1) / 1000 + 1)
                else strings.get(R.string.bitwarden_message_server_unavailable)
            throw IOException(message, error)
        }
    }

    override suspend fun listDirectory(path: String?): List<FileSourceEntry> =
        withContext(Dispatchers.IO) {
            val targetUrl = WebDavKeePassFileSource.buildRemoteUrl(
                normalizedServerUrl, path
            )
            val resources: List<DavResource> = directories.list(targetUrl)
            resources.filterNot { it.name == "." || it.name == ".." ||
                WebDavUrlBuilder.isCollectionItself(targetUrl, it.href?.toString())
            }.map { resource ->
                FileSourceEntry(
                    name = resource.name,
                    path = WebDavKeePassFileSource.buildChildPath(
                        WebDavKeePassFileSource.normalizeOptionalRemotePath(path), resource.name,
                        strings = strings,
                    ),
                    isDirectory = resource.isDirectory,
                    lastModified = resource.modified?.time,
                    sizeBytes = resource.contentLength
                )
            }.sortedWith(
                compareByDescending<FileSourceEntry> { it.isDirectory }.thenBy { it.name.lowercase() }
            )
        }

    override suspend fun createDirectory(
        parentPath: String?,
        name: String
    ): FileSourceEntry = withContext(Dispatchers.IO) {
        val sanitizedName = name.trim().trim('/').ifBlank {
            throw IOException(strings.get(R.string.cloud_message_foldername_required))
        }
        val normalizedParent = WebDavKeePassFileSource.normalizeOptionalRemotePath(parentPath)
        val targetPath = if (normalizedParent.isBlank()) sanitizedName
        else "$normalizedParent/$sanitizedName"
        val targetUrl = WebDavKeePassFileSource.buildRemoteUrl(normalizedServerUrl, targetPath)

        if (webDavPathExists(targetUrl)) {
            throw IOException(strings.get(R.string.cloud_message_folder_exists_path, sanitizedName))
        }

        directories.createDirectory(targetUrl)
        FileSourceEntry(
            name = sanitizedName,
            path = targetPath,
            isDirectory = true
        )
    }

    override suspend fun createPlaceholderFile(
        parentPath: String?,
        name: String
    ): FileSourceEntry = withContext(Dispatchers.IO) {
        writeFile(parentPath, name, ByteArray(0))
    }

    override suspend fun writeFile(
        parentPath: String?,
        name: String,
        bytes: ByteArray
    ): FileSourceEntry = withContext(Dispatchers.IO) {
        val sanitizedName = name.trim().trim('/').ifBlank {
            throw IOException(strings.get(R.string.cloud_message_filename_required))
        }
        val normalizedParent = WebDavKeePassFileSource.normalizeOptionalRemotePath(parentPath)
        val targetPath = if (normalizedParent.isBlank()) sanitizedName
        else "$normalizedParent/$sanitizedName"
        val targetUrl = WebDavKeePassFileSource.buildRemoteUrl(normalizedServerUrl, targetPath)

        if (webDavPathExists(targetUrl)) {
            throw IOException(strings.get(R.string.cloud_message_file_exists_path, sanitizedName))
        }

        // Auto-create intermediate directories
        if (normalizedParent.isNotBlank()) {
            ensureDirectoryPathExists(normalizedParent)
        }

        sardine.put(targetUrl, bytes, "application/octet-stream")
        FileSourceEntry(
            name = sanitizedName,
            path = targetPath,
            isDirectory = false,
            sizeBytes = bytes.size.toLong()
        )
    }

    override suspend fun readFile(path: String): ByteArray = withContext(Dispatchers.IO) {
        val targetUrl = WebDavKeePassFileSource.buildRemoteUrl(normalizedServerUrl, path)
        sardine.get(targetUrl).use { input -> input.readBytes() }
    }

    /** File-to-file download used by MDBX2; avoids keeping a Blob in the JVM heap. */
    suspend fun readFileTo(path: String, destination: File) = withContext(Dispatchers.IO) {
        val normalizedPath = WebDavKeePassFileSource.normalizeOptionalRemotePath(path)
        require(normalizedPath.isNotBlank()) { strings.get(R.string.cloud_message_path_required) }
        val targetUrl = WebDavKeePassFileSource.buildRemoteUrl(normalizedServerUrl, normalizedPath)
        val parent = destination.parentFile ?: throw IOException(strings.get(R.string.cloud_message_download_directory_missing))
        check(parent.exists() || parent.mkdirs()) { strings.get(R.string.cloud_message_download_directory_create) }
        val temporary = File.createTempFile(".mdbx-download-", ".tmp", parent)
        try {
            objectTransfer.download(targetUrl, temporary)
            currentCoroutineContext().ensureActive()
            try {
                Files.move(
                    temporary.toPath(),
                    destination.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING
                )
            } catch (_: Exception) {
                if (!temporary.renameTo(destination)) {
                    throw IOException(strings.get(R.string.cloud_message_download_finalize, "WebDAV"))
                }
            }
        } finally {
            if (temporary.exists()) temporary.delete()
        }
    }

    /** Returns metadata for an exact path, or null when the path is absent. */
    suspend fun statPath(path: String): FileSourceEntry? = withContext(Dispatchers.IO) {
        val normalizedPath = WebDavKeePassFileSource.normalizeOptionalRemotePath(path)
        if (normalizedPath.isBlank()) return@withContext null
        val targetUrl = WebDavKeePassFileSource.buildRemoteUrl(normalizedServerUrl, normalizedPath)
        val direct = try {
            directories.list(targetUrl, 0)
        } catch (error: IOException) {
            if (isNotFound(error)) return@withContext null
            throw error
        }
        val directMatch = direct.firstOrNull { resource ->
            normalizeResourceUrl(resource.href?.toString())
                .equals(normalizeResourceUrl(targetUrl), ignoreCase = true)
        } ?: direct.firstOrNull { it.name.equals(normalizedPath.substringAfterLast('/'), ignoreCase = true) }
        val resource = directMatch ?: run {
            val parentPath = WebDavKeePassFileSource.parentPathOf(normalizedPath, strings = strings)
            val parentUrl = WebDavMdbxSourceUrl(normalizedServerUrl, parentPath)
            listOrEmptyWhenNotFound { directories.list(parentUrl) }
                .firstOrNull { it.name.equals(normalizedPath.substringAfterLast('/'), ignoreCase = true) }
        } ?: return@withContext null
        FileSourceEntry(
            id = resource.href?.toString(),
            name = resource.name,
            path = normalizedPath,
            isDirectory = resource.isDirectory,
            // Only an ETag is a valid If-Match token. Timestamps and sizes are
            // useful metadata but cannot safely protect a conditional PUT.
            versionToken = resource.etag?.takeIf { it.isNotBlank() },
            lastModified = resource.modified?.time,
            sizeBytes = resource.contentLength
        )
    }

    /**
     * Uploads an immutable or conditionally replaced object from disk.
     * CREATE_ONLY treats an existing byte-identical object as success and
     * rejects a same-name/different-content collision.
     */
    suspend fun writeFileFrom(
        path: String,
        source: File,
        mode: MdbxRemoteWriteMode = MdbxRemoteWriteMode.CREATE_ONLY,
        expectedVersion: String? = null
    ): FileSourceEntry = withContext(Dispatchers.IO) {
        MdbxRemoteSyncPaths.requireRegularFile(source)
        val normalizedPath = WebDavKeePassFileSource.normalizeOptionalRemotePath(path)
        require(normalizedPath.isNotBlank()) { strings.get(R.string.cloud_message_filename_required) }
        val parentPath = WebDavKeePassFileSource.parentPathOf(normalizedPath, strings = strings)
        val targetUrl = WebDavKeePassFileSource.buildRemoteUrl(normalizedServerUrl, normalizedPath)
        // Some providers (including Jianguoyun) ignore conditional PUT headers.
        // Keep the preflight to protect known immutable content / stale versions;
        // headers still protect the race on providers that implement them. This
        // cannot promise atomic conditional replacement on an incompatible server.
        // These probes are safe to repeat before any file bytes are sent. They share
        // the transport's retry budget; a lost PUT acknowledgment is handled separately.
        val existing = metadataRetry.run(recheckAfterDisconnect = true) {
            if (parentPath.isNotBlank()) ensureDirectoryPathExists(parentPath)
            statPath(normalizedPath)
        }
        if (mode == MdbxRemoteWriteMode.CREATE_ONLY && existing != null) {
            if (isSameImmutableContent(normalizedPath, existing, source)) return@withContext existing
            throw IOException(strings.get(R.string.cloud_message_immutable_differs_path, normalizedPath))
        }
        if (mode == MdbxRemoteWriteMode.IF_MATCH) {
            val requiredVersion = expectedVersion?.takeIf(String::isNotBlank)
                ?: throw IllegalArgumentException("WebDAV conditional replacement requires an ETag")
            if (existing?.versionToken != requiredVersion) {
                throw KeePassSourceChangedException(strings.get(R.string.cloud_message_remote_changed))
            }
        }
        // A postflight can fail after a durable upload and falsely report failure.
        val etag = try {
            objectTransfer.write(targetUrl, source, mode, expectedVersion)
        } catch (error: WebDavPreconditionException) {
            if (mode == MdbxRemoteWriteMode.CREATE_ONLY) {
                val raced = metadataRetry.run(recheckAfterDisconnect = true) { statPath(normalizedPath) }
                if (raced != null && isSameImmutableContent(normalizedPath, raced, source)) {
                    return@withContext raced
                }
                throw IOException(strings.get(R.string.cloud_message_immutable_differs_path, normalizedPath), error)
            }
            throw IOException(strings.get(R.string.cloud_message_remote_changed), error)
        }
        FileSourceEntry(
            name = normalizedPath.substringAfterLast('/'),
            path = normalizedPath,
            isDirectory = false,
            versionToken = etag,
            sizeBytes = source.length()
        )
    }

    private suspend fun isSameImmutableContent(
        normalizedPath: String,
        existing: FileSourceEntry,
        source: File
    ): Boolean {
        if (existing.isDirectory) throw IOException(strings.get(R.string.cloud_message_remote_is_directory_path, normalizedPath))
        if (existing.sizeBytes != null && existing.sizeBytes != source.length()) return false
        val comparisonDirectory = source.parentFile
            ?: throw IOException("MDBX2 comparison source has no parent directory")
        val temporary = File.createTempFile(".mdbx-compare-", ".tmp", comparisonDirectory)
        return try {
            readFileTo(normalizedPath, temporary)
            temporary.length() == source.length() &&
                MdbxRemoteSyncPaths.sha256Hex(temporary) == MdbxRemoteSyncPaths.sha256Hex(source)
        } finally {
            temporary.delete()
        }
    }

    suspend fun ensureDirectoryPath(path: String) = withContext(Dispatchers.IO) {
        ensureDirectoryPathExists(WebDavKeePassFileSource.normalizeOptionalRemotePath(path))
    }

    suspend fun overwriteFile(path: String, bytes: ByteArray) = withContext(Dispatchers.IO) {
        val normalizedPath = WebDavKeePassFileSource.normalizeOptionalRemotePath(path)
        val targetUrl = WebDavKeePassFileSource.buildRemoteUrl(normalizedServerUrl, normalizedPath)
        sardine.put(targetUrl, bytes, "application/octet-stream")
    }

    /**
     * Recursively create intermediate directories on WebDAV server.
     * Skips directories that already exist.
     */
    private fun ensureDirectoryPathExists(path: String) = synchronized(verifiedDirectories) {
        val missing = mutableListOf<String>()
        var parent = path
        try {
            // In normal use most of the path already exists. Check the target first,
            // walking up only for 404s, then create the missing directories in order.
            while (parent.isNotEmpty() && parent !in verifiedDirectories) {
                val url = WebDavKeePassFileSource.buildRemoteUrl(normalizedServerUrl, parent)
                // A complete snapshot already identified missing generation parents. MKCOL
                // is create-only, and the 405 race below still verifies the resulting path.
                val listed = listedStreamsRoot?.let { parent.startsWith("$it/") } == true
                if (!listed && directoryExists(url)) {
                    verifiedDirectories.add(parent)
                    break
                }
                missing += parent
                parent = parent.substringBeforeLast('/', "")
            }
            for (directory in missing.asReversed()) {
                val url = WebDavKeePassFileSource.buildRemoteUrl(normalizedServerUrl, directory)
                try {
                    directories.createDirectory(url)
                } catch (error: SardineException) {
                    // Another client may have created it since our 404.
                    if (error.statusCode != 405 || !directoryExists(url)) throw error
                }
                verifiedDirectories.add(directory)
            }
        } catch (error: IOException) {
            verifiedDirectories.clear()
            listedStreamsRoot = null
            throw error
        }
    }

    private fun directoryExists(url: String): Boolean {
        val resources = try {
            directories.list(url, 0)
        } catch (error: IOException) {
            if (isNotFound(error)) return false
            throw error
        }
        if (resources.isEmpty() || resources.none { it.isDirectory }) {
            throw IOException("WebDAV directory path does not reference a collection")
        }
        return true
    }

    private fun normalizeResourceUrl(url: String?): String = url.orEmpty().trimEnd('/')

    private fun WebDavMdbxSourceUrl(server: String, path: String): String =
        WebDavKeePassFileSource.buildRemoteUrl(server, path).ifBlank { server }

    private fun webDavPathExists(targetUrl: String): Boolean {
        return try {
            directories.list(targetUrl, 1)
            true
        } catch (error: Throwable) {
            if (isNotFound(error)) false else throw error
        }
    }

    private fun <T> listOrEmptyWhenNotFound(block: () -> List<T>): List<T> {
        return try {
            block()
        } catch (error: Throwable) {
            if (isNotFound(error)) emptyList() else throw error
        }
    }

    private fun isNotFound(error: Throwable): Boolean =
        WebDavErrorClassifier.classify(error).kind == WebDavErrorKind.NotFound
}
