package takagi.ru.monica.backup

import android.content.Context
import androidx.room.InvalidationTracker
import java.io.File
import java.util.Date
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import takagi.ru.monica.R
import takagi.ru.monica.data.BackupPreferences
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.repository.PasswordRepository
import takagi.ru.monica.repository.SecureItemRepository
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.steam.data.SteamDatabase
import takagi.ru.monica.sync.*
import takagi.ru.monica.utils.*

@Serializable
internal data class GoogleBackupLocation(val account: String, val folderId: String, val label: String) {
    init { require(account.isNotBlank() && folderId.isNotBlank()) }
}

internal class GoogleBackupSettings(context: Context) {
    private val security = SecurityManager(context.applicationContext)
    fun read(): GoogleBackupLocation? = security.getProtectedString(KEY)?.let { Json.decodeFromString(GoogleBackupLocation.serializer(), it) }
    fun save(value: GoogleBackupLocation) = security.putProtectedString(KEY, Json.encodeToString(GoogleBackupLocation.serializer(), value))
    private companion object { const val KEY = "gdrive_backup_location_v1" }
}

/** The private Drive app property identifies Monica backups even on a fresh installation. */
internal object GoogleBackupIdentity {
    private const val PREFIX = "backup-v1:"
    private val digest = Regex("[a-f0-9]{64}")
    fun marker(sha: String): String { require(digest.matches(sha)); return PREFIX + sha }
    fun sha(kind: String?): String? = kind?.takeIf { it.startsWith(PREFIX) }?.removePrefix(PREFIX)?.takeIf(digest::matches)
}

internal data class GoogleBackupRecord(val location: GoogleBackupLocation, val file: BackupFile, val sha: String)

internal fun DriveItem.backupIn(location: GoogleBackupLocation): GoogleBackupRecord? {
    val digest = GoogleBackupIdentity.sha(kind) ?: return null
    if (folder || size == null || size <= 0 || sha256 != digest) return null
    return GoogleBackupRecord(location, BackupFile(name, id, size, Date(modified ?: 0)), digest)
}

/** Capture both the account and folder for the lifetime of an operation; never re-resolve them by name. */
internal class GoogleDriveBackup(private val context: Context, val location: GoogleBackupLocation,
    private val drive: GoogleDriveFiles = GoogleDriveFiles(context, location.account)) {
    private val settings by lazy { GoogleBackupSettings(context) }

    suspend fun history(): List<GoogleBackupRecord> = drive.list(location.folderId)
        .mapNotNull { it.backupIn(location) }.sortedByDescending { it.file.modified.time }

    private suspend fun gate(): () -> Unit {
        val generation = SessionManager.lockGeneration.value
        val visibility = FolderBackupRunner.foregroundEpoch.get()
        val job = currentCoroutineContext()
        return {
            job.ensureActive()
            if (!FolderBackupRunner.authorized(generation) || FolderBackupRunner.foregroundEpoch.get() != visibility)
                throw CancellationException("Backup session ended")
        }
    }

    private fun checkLocation() = check(settings.read() == location) { context.getString(R.string.cloud_message_remote_changed) }

    suspend fun create(passwords: PasswordRepository, items: SecureItemRepository, options: BackupPreferences,
        password: String) = withContext(Dispatchers.IO) {
        require(password.isNotBlank() && options.hasAnyEnabled() && !options.includeWebDavConfig)
        val authorized = gate()
        authorized()
        when (val result = SyncTaskRunner.requestAndAwait(SyncRequest(
            requestId = SyncDiagnostics.nextTaskId("backup-google-drive"), target = SyncTarget.Backup(SyncBackupProvider.GOOGLE_DRIVE),
            trigger = SyncTrigger.MANUAL, createdAtMillis = System.currentTimeMillis(), mode = SyncMode.FOREGROUND,
            networkPolicy = SyncNetworkPolicy.REQUIRED), cancelWhenWaiterCancelled = true) {
            withContext(Dispatchers.IO) {
                authorized(); checkLocation()
                val (file, report) = stableArchive(context) {
                    val security = SecurityManager(context)
                    val localPasswords = if (options.includePasswords) passwords.getAllLocalPasswordEntries().map {
                        authorized(); it.copy(password = security.decryptData(it.password))
                    } else emptyList()
                    WebDavHelper(context).createBackupZip(localPasswords, items.getAllLocalItems(),
                        preferences = options, contentScope = BackupContentScope.MONICA_LOCAL_ONLY,
                        allowBackupEncryption = true, backupEncryptionPassword = password).getOrThrow()
                }
                try {
                    check(report.success && report.dataComplete && report.failedItems.isEmpty() && report.skippedItems.isEmpty()) {
                        context.getString(R.string.folder_backup_incomplete)
                    }
                    publish(file, authorized)
                } finally { file.delete() }
            }
        }) {
            is SyncTaskAwaitResult.Completed -> Unit
            is SyncTaskAwaitResult.Failed -> throw result.error
            is SyncTaskAwaitResult.Canceled -> throw CancellationException("Backup canceled")
            is SyncTaskAwaitResult.Merged -> error(context.getString(R.string.webdav_backup_in_progress))
            else -> error(context.getString(R.string.webdav_create_backup_failed))
        }
    }

    /** The folder backup worker's persistent counter is disabled unless folder backups are configured.
     * Observe explicitly for this capture, then upload the resulting immutable encrypted snapshot. */
    @android.annotation.SuppressLint("RestrictedApi")
    private suspend fun stableArchive(context: Context, generate: suspend () -> Pair<File, takagi.ru.monica.data.BackupReport>): Pair<File, takagi.ru.monica.data.BackupReport> {
        val changed = AtomicBoolean()
        val local = PasswordDatabase.getDatabase(context).invalidationTracker
        val steam = SteamDatabase.getDatabase(context).invalidationTracker
        fun observer(vararg tables: String) = object : InvalidationTracker.Observer(tables) {
            override fun onInvalidated(tables: Set<String>) { changed.set(true) }
        }
        val localObserver = observer("password_entries", "secure_items", "custom_fields", "attachments", "passkeys",
            "password_history_entries", "categories", "local_keepass_databases")
        val steamObserver = observer("steam_accounts")
        local.addObserver(localObserver)
        try {
            steam.addObserver(steamObserver)
            try {
                local.refreshVersionsSync(); steam.refreshVersionsSync(); changed.set(false)
                val result = generate()
                try {
                    local.refreshVersionsSync(); steam.refreshVersionsSync()
                    check(!changed.get()) { context.getString(R.string.google_drive_backup_local_changed) }
                    return result
                } catch (e: Throwable) { result.first.delete(); throw e }
            } finally { steam.removeObserver(steamObserver) }
        } finally { local.removeObserver(localObserver) }
    }

    internal suspend fun publish(file: File, authorized: () -> Unit) {
        check(EncryptionHelper.hasEncryptedFileHeader(file))
        val size = file.length()
        val sha = file.inputStream().use { FolderBackupPolicy.digest(it, size, authorized) }
        val kind = GoogleBackupIdentity.marker(sha)
        authorized(); checkLocation()
        val entry = drive.upload(location.folderId, file.name.removeSuffix(".enc.zip") + "_permanent.enc.zip", file, kind)
        check(entry.size == size && entry.kind == kind && entry.sha256 == sha) {
            context.getString(R.string.cloud_message_upload_unconfirmed, "Google Drive")
        }
        authorized()
    }

    suspend fun read(record: GoogleBackupRecord, password: String?, overwrite: Boolean, restoreConfig: Boolean?): Result<RestoreResult> {
        require(record.location == location)
        if (password.isNullOrEmpty()) return Result.failure(WebDavHelper.PasswordRequiredException(context.getString(R.string.backup_password_required)))
        val authorized = gate()
        return BackupTemporaryFiles.deliverOnIo(discard = { it.getOrNull()?.content?.portableAttachments?.close() }) {
            try {
                authorized(); checkLocation()
                BackupTemporaryFiles.create(context.cacheDir).use { temp ->
                    val file = temp.file("download.zip")
                    drive.download(record.file.path, file)
                    check(file.inputStream().use { FolderBackupPolicy.digest(it, record.file.size, authorized) } == record.sha &&
                        EncryptionHelper.hasEncryptedFileHeader(file)) { context.getString(R.string.cloud_message_remote_changed) }
                    authorized(); checkLocation()
                    WebDavHelper(context).restoreFromBackupFile(file, password, overwrite, restoreConfig).also { result ->
                        try { authorized() } catch (e: CancellationException) {
                            result.getOrNull()?.content?.portableAttachments?.close(); throw e
                        }
                    }
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { Result.failure(e) }
        }
    }

    suspend fun trash(record: GoogleBackupRecord) = withContext(Dispatchers.IO) {
        val authorized = gate()
        authorized(); checkLocation()
        require(record.location == location)
        // Recheck membership under the same parent and private backup marker before trashing the ID.
        check(history().any { it.file.path == record.file.path && it.sha == record.sha }) { context.getString(R.string.cloud_message_remote_changed) }
        authorized(); checkLocation(); drive.trash(record.file.path)
    }
}
