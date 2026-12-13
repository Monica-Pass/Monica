package takagi.ru.monica.backup

import android.content.Context
import android.database.Cursor
import androidx.room.RoomDatabase
import java.security.MessageDigest
import java.io.File
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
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
    // Separate protected entries keep the secret out of the location, UI state and backup metadata.
    private fun passwordKey(account: String): String {
        require(account.isNotBlank())
        return "gdrive_backup_password_v1:$account"
    }
    fun password(account: String): String? = security.getProtectedString(passwordKey(account))
    fun setPassword(account: String, password: String?) {
        require(password == null || password.isNotBlank())
        security.putProtectedString(passwordKey(account), password)
    }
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
        password: String? = null) = withContext(Dispatchers.IO) {
        require(options.hasAnyEnabled() && !options.includeWebDavConfig)
        val authorized = gate()
        authorized()
        when (val result = SyncTaskRunner.requestAndAwait(SyncRequest(
            requestId = SyncDiagnostics.nextTaskId("backup-google-drive"), target = SyncTarget.Backup(SyncBackupProvider.GOOGLE_DRIVE),
            trigger = SyncTrigger.MANUAL, createdAtMillis = System.currentTimeMillis(), mode = SyncMode.FOREGROUND,
            networkPolicy = SyncNetworkPolicy.REQUIRED), cancelWhenWaiterCancelled = true) {
            withContext(Dispatchers.IO) {
                authorized(); checkLocation()
                val secret = password ?: settings.password(location.account)
                check(!secret.isNullOrBlank()) { context.getString(R.string.zip_backup_password_required) }
                val (file, report) = stableArchive(options, authorized) {
                    val security = SecurityManager(context)
                    val localPasswords = if (options.includePasswords) passwords.getAllLocalPasswordEntries().map {
                        authorized(); it.copy(password = security.decryptData(it.password))
                    } else emptyList()
                    WebDavHelper(context).createBackupZip(localPasswords, items.getAllLocalItems(),
                        preferences = options, contentScope = BackupContentScope.MONICA_LOCAL_ONLY,
                        allowBackupEncryption = true, backupEncryptionPassword = secret).getOrThrow()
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

    // Room notifications are asynchronous: refreshVersionsSync can return while a notification
    // is already in flight. Compare the exported rows directly, without locking Room during ZIP I/O.
    private fun archiveRevision(options: BackupPreferences, authorized: () -> Unit): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = java.nio.ByteBuffer.allocate(Long.SIZE_BYTES)
        fun number(value: Long) {
            digest.update(bytes.putLong(0, value).array())
        }
        fun scan(db: RoomDatabase, query: String) {
            db.openHelper.readableDatabase.query("$query ORDER BY id").use { rows ->
                number(rows.count.toLong())
                number(rows.columnCount.toLong())
                while (rows.moveToNext()) {
                    if (rows.position % 128 == 0) authorized()
                    for (column in 0 until rows.columnCount) {
                        val type = rows.getType(column)
                        digest.update(type.toByte())
                        when (type) {
                            Cursor.FIELD_TYPE_NULL -> Unit
                            Cursor.FIELD_TYPE_INTEGER -> number(rows.getLong(column))
                            Cursor.FIELD_TYPE_FLOAT -> number(rows.getDouble(column).toBits())
                            else -> {
                                val value = if (type == Cursor.FIELD_TYPE_BLOB) rows.getBlob(column)
                                    else rows.getString(column).toByteArray()
                                number(value.size.toLong())
                                digest.update(value)
                            }
                        }
                    }
                }
            }
        }
        val db = PasswordDatabase.getDatabase(context)
        val localPasswords = "bitwarden_vault_id IS NULL AND keepassDatabaseId IS NULL AND mdbx_database_id IS NULL"
        val trash = if (options.includeTrash) " OR isDeleted = 1" else ""
        db.runInTransaction {
            scan(db, "SELECT * FROM categories")
            scan(db, "SELECT * FROM password_entries WHERE ($localPasswords)$trash")
            // Stale external IDs without a concrete binding can still be local secure items.
            scan(db, "SELECT * FROM secure_items WHERE (bitwarden_cipher_id IS NULL OR trim(bitwarden_cipher_id) = '')$trash")
            if (options.includePasswords) {
                val owners = "SELECT id FROM password_entries WHERE $localPasswords"
                scan(db, "SELECT * FROM custom_fields WHERE entry_id IN ($owners)")
                scan(db, "SELECT * FROM password_history_entries WHERE entry_id IN ($owners)")
            }
            scan(db, "SELECT * FROM attachments")
            if (options.includePasskeys) scan(db, "SELECT * FROM passkeys")
            if (options.includeLocalKeePass) scan(db, "SELECT * FROM local_keepass_databases")
        }
        if (options.includeAuthenticators) {
            val steam = SteamDatabase.getDatabase(context)
            steam.runInTransaction { scan(steam, "SELECT * FROM steam_accounts") }
        }
        return digest.digest()
    }

    internal suspend fun <T> stableArchive(options: BackupPreferences, authorized: () -> Unit,
        generate: suspend () -> Pair<File, T>): Pair<File, T> {
        repeat(2) { attempt ->
            if (attempt > 0) delay(500)
            authorized()
            val before = archiveRevision(options, authorized)
            val result = generate()
            var accepted = false
            try {
                authorized()
                val after = archiveRevision(options, authorized)
                authorized()
                if (before.contentEquals(after)) {
                    accepted = true
                    return result
                }
            } finally { if (!accepted) result.first.delete() }
        }
        error(context.getString(R.string.google_drive_backup_local_changed))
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
