package takagi.ru.monica.utils

import takagi.ru.monica.R

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import takagi.ru.monica.security.SecurityManager
import java.io.File
import java.util.Date

data class OneDriveBackupConfig(
    val accountId: String,
    val displayName: String,
    val username: String,
    val folderPath: String
)

class OneDriveBackupHelper internal constructor(
    context: Context,
    private val sourceFactory: ((String, String?) -> OneDriveKeePassFileSource)?
) {
    constructor(context: Context) : this(context, null)

    private fun source(accountId: String, path: String? = null): OneDriveKeePassFileSource =
        sourceFactory?.invoke(accountId, path) ?: OneDriveKeePassFileSource(
            context = appContext, accountIdentifier = accountId, remotePath = path
        )
    private val strings = AppLocaleStringResolver(context)
    private val appContext = context.applicationContext
    private val authManager = OneDriveAuthManager(appContext)
    private val securityManager = SecurityManager(appContext)

    fun getConfig(): OneDriveBackupConfig? {
        val prefs = preferences()
        migrateLegacyConfigIfNeeded(prefs)
        val accountId = securityManager.getProtectedString(SECURE_KEY_ACCOUNT_ID)?.takeIf { it.isNotBlank() } ?: return null
        // Empty paths represent the drive root. Older saves removed the empty
        // protected value, so an existing account with no path also means root.
        val folderPath = OneDriveKeePassFileSource.normalizeOptionalRemotePath(
            securityManager.getProtectedString(SECURE_KEY_FOLDER_PATH)
        )
        return OneDriveBackupConfig(
            accountId = accountId,
            displayName = securityManager.getProtectedString(SECURE_KEY_DISPLAY_NAME).orEmpty().ifBlank { "OneDrive" },
            username = securityManager.getProtectedString(SECURE_KEY_USERNAME).orEmpty(),
            folderPath = folderPath
        )
    }

    fun isConfigured(): Boolean = getConfig() != null

    fun saveConfig(session: OneDriveAccountSession, folderPath: String) {
        val normalizedFolderPath = OneDriveKeePassFileSource.normalizeOptionalRemotePath(folderPath)
        preferences().edit()
            .remove(KEY_ACCOUNT_ID)
            .remove(KEY_DISPLAY_NAME)
            .remove(KEY_USERNAME)
            .remove(KEY_FOLDER_PATH)
            .apply()
        securityManager.putProtectedString(SECURE_KEY_ACCOUNT_ID, session.accountId)
        securityManager.putProtectedString(SECURE_KEY_DISPLAY_NAME, session.displayName)
        securityManager.putProtectedString(SECURE_KEY_USERNAME, session.username)
        securityManager.putProtectedString(SECURE_KEY_FOLDER_PATH, normalizedFolderPath.ifEmpty { "/" })
    }

    fun clearConfig() {
        preferences().edit().clear().apply()
        securityManager.removeProtectedString(SECURE_KEY_ACCOUNT_ID)
        securityManager.removeProtectedString(SECURE_KEY_DISPLAY_NAME)
        securityManager.removeProtectedString(SECURE_KEY_USERNAME)
        securityManager.removeProtectedString(SECURE_KEY_FOLDER_PATH)
    }

    suspend fun getConfiguredSession(): OneDriveAccountSession? {
        val config = getConfig() ?: return null
        return runCatching { authManager.acquireAccessToken(config.accountId) }
            .getOrElse { error ->
                if (error.isOneDriveAuthTemporarilyUnavailable()) throw error
                null
            }
    }

    suspend fun listDirectory(accountId: String, currentPath: String?): List<FileSourceEntry> {
        return source(accountId).listDirectory(currentPath)
    }

    internal suspend fun loadBackupDirectory(accountId: String, currentPath: String?): OneDriveBackupDirectory = withContext(Dispatchers.IO) {
        OneDriveBackupDirectory(listDirectory(accountId, currentPath))
    }

    suspend fun createFolder(accountId: String, currentPath: String?, name: String): FileSourceEntry {
        return source(accountId).createDirectory(currentPath, name)
    }

    suspend fun listBackups(): Result<List<BackupFile>> = withContext(Dispatchers.IO) {
        runCatching {
            val config = getConfig() ?: throw IllegalStateException(strings.get(R.string.cloud_message_onedrive_backup_unconfigured))
            val backups = loadBackupDirectory(config.accountId, config.folderPath).backups
            Log.d(TAG, "Listed OneDrive backups: count=${backups.size}")
            backups
        }
    }

    private fun permanentName(name: String, partial: Boolean = false): String {
        val extension = if (name.endsWith(".enc.zip")) ".enc.zip" else ".zip"
        val suffix = if (partial) "_partial_permanent" else "_permanent"
        return name.removeSuffix(extension) + suffix + extension
    }

    suspend fun uploadBackup(file: File, isPermanent: Boolean, partial: Boolean = false,
        expected: OneDriveBackupConfig? = null, authorized: () -> Unit = {}): Result<BackupFile> = withContext(Dispatchers.IO) {
        runCatching {
            authorized()
            val config = getConfig() ?: throw IllegalStateException(strings.get(R.string.cloud_message_onedrive_backup_unconfigured))
            check(expected == null || config == expected) { strings.get(R.string.cloud_message_remote_changed) }
            if (partial) {
                require(EncryptionHelper.hasEncryptedFileHeader(file)) { strings.get(R.string.passkey_partial_requires_encryption) }
            }
            val targetName = if (isPermanent || partial) permanentName(file.name, partial) else file.name
            Log.i(
                TAG,
                "Uploading OneDrive backup: sizeBytes=${file.length()}, permanent=$isPermanent"
            )
            val targetPath = OneDriveKeePassFileSource.buildChildPath(config.folderPath, targetName, strings = strings)
            currentCoroutineContext().ensureActive()
            authorized()
            val written = source(config.accountId, targetPath).writeFrom(file, MdbxRemoteWriteMode.CREATE_ONLY)
            authorized()
            if (!partial) cleanupBackups(protectedBackupName = targetName, expected = config, authorized = authorized)
                .onSuccess { deleted ->
                    Log.i(TAG, "OneDrive backup cleanup completed after upload: deleted=$deleted")
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    Log.w(TAG, "OneDrive backup cleanup failed after upload: ${error.javaClass.simpleName}")
                }
            BackupFile(
                name = targetName,
                path = targetPath,
                size = file.length(),
                modified = Date(written.lastModified ?: System.currentTimeMillis())
            )
        }
    }

    suspend fun downloadBackup(backupFile: BackupFile, destFile: File): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val config = getConfig() ?: throw IllegalStateException(strings.get(R.string.cloud_message_onedrive_backup_unconfigured))
            source(config.accountId, backupFile.path).readTo(destFile)
            destFile
        }
    }

    suspend fun deleteBackup(backupFile: BackupFile): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val config = getConfig() ?: throw IllegalStateException(strings.get(R.string.cloud_message_onedrive_backup_unconfigured))
            source(config.accountId).deleteEntry(backupFile.path)
            true
        }
    }

    suspend fun markBackupAsPermanent(backupFile: BackupFile): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            if (backupFile.isPermanent) return@runCatching true
            val config = getConfig() ?: throw IllegalStateException(strings.get(R.string.cloud_message_onedrive_backup_unconfigured))
            val newName = permanentName(backupFile.name)
            source(config.accountId).renameEntry(backupFile.path, newName)
            true
        }
    }

    suspend fun unmarkPermanent(backupFile: BackupFile): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            if (!backupFile.isPermanent) return@runCatching true
            val config = getConfig() ?: throw IllegalStateException(strings.get(R.string.cloud_message_onedrive_backup_unconfigured))
            val newName = backupFile.name.replace("_permanent", "")
            source(config.accountId).renameEntry(backupFile.path, newName)
            true
        }
    }

    suspend fun cleanupBackups(protectedBackupName: String? = null, expected: OneDriveBackupConfig? = null,
        authorized: () -> Unit = {}): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val config = expected ?: getConfig() ?: error(strings.get(R.string.cloud_message_onedrive_backup_unconfigured))
            fun checkTarget() {
                authorized()
                check(getConfig() == config) { strings.get(R.string.cloud_message_remote_changed) }
            }
            checkTarget()
            val backups = loadBackupDirectory(config.accountId, config.folderPath).backups
                .filter { BackupRetentionPolicy.isManagedTemporaryBackup(it.name) }
            val expiredBackups = BackupRetentionPolicy.expiredTemporaryBackupsToDelete(backups)
                .filterNot { it.name == protectedBackupName }
            Log.i(
                TAG,
                "OneDrive cleanup scan: total=${backups.size}, " +
                    "temporary=${backups.count { !it.isPermanent }}, candidates=${expiredBackups.size}"
            )
            var deleted = 0
            expiredBackups.forEach { backup ->
                Log.d(TAG, "Deleting expired OneDrive backup")
                currentCoroutineContext().ensureActive()
                checkTarget()
                source(config.accountId).deleteEntry(backup.path)
                deleted++
            }
            deleted
        }
    }

    fun formatFileSize(bytes: Long): String {
        return when {
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> "${bytes / 1024} KB"
            else -> String.format("%.2f MB", bytes / (1024.0 * 1024.0))
        }
    }

    private fun preferences() = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun migrateLegacyConfigIfNeeded(prefs: android.content.SharedPreferences) {
        val legacyAccountId = prefs.getString(KEY_ACCOUNT_ID, null)
        val legacyDisplayName = prefs.getString(KEY_DISPLAY_NAME, null)
        val legacyUsername = prefs.getString(KEY_USERNAME, null)
        val legacyFolderPath = prefs.getString(KEY_FOLDER_PATH, null)
        val hasLegacyValues =
            !legacyAccountId.isNullOrBlank() ||
                !legacyDisplayName.isNullOrBlank() ||
                !legacyUsername.isNullOrBlank() ||
                !legacyFolderPath.isNullOrBlank()
        if (!hasLegacyValues) return

        if (securityManager.getProtectedString(SECURE_KEY_ACCOUNT_ID).isNullOrBlank()) {
            securityManager.putProtectedString(SECURE_KEY_ACCOUNT_ID, legacyAccountId)
        }
        if (securityManager.getProtectedString(SECURE_KEY_DISPLAY_NAME).isNullOrBlank()) {
            securityManager.putProtectedString(SECURE_KEY_DISPLAY_NAME, legacyDisplayName)
        }
        if (securityManager.getProtectedString(SECURE_KEY_USERNAME).isNullOrBlank()) {
            securityManager.putProtectedString(SECURE_KEY_USERNAME, legacyUsername)
        }
        if (securityManager.getProtectedString(SECURE_KEY_FOLDER_PATH).isNullOrBlank()) {
            securityManager.putProtectedString(SECURE_KEY_FOLDER_PATH, legacyFolderPath)
        }

        prefs.edit()
            .remove(KEY_ACCOUNT_ID)
            .remove(KEY_DISPLAY_NAME)
            .remove(KEY_USERNAME)
            .remove(KEY_FOLDER_PATH)
            .apply()
    }

    companion object {
        private const val TAG = "OneDriveBackupHelper"
        private const val PREFS_NAME = "onedrive_backup_config"
        private const val KEY_ACCOUNT_ID = "account_id"
        private const val KEY_DISPLAY_NAME = "display_name"
        private const val KEY_USERNAME = "username"
        private const val KEY_FOLDER_PATH = "folder_path"
        private const val SECURE_KEY_ACCOUNT_ID = "onedrive_backup_account_id"
        private const val SECURE_KEY_DISPLAY_NAME = "onedrive_backup_display_name"
        private const val SECURE_KEY_USERNAME = "onedrive_backup_username"
        private const val SECURE_KEY_FOLDER_PATH = "onedrive_backup_folder_path"
    }
}
