package takagi.ru.monica.utils

import androidx.room.withTransaction
import takagi.ru.monica.data.isBitwardenLinkedCategory
import takagi.ru.monica.data.isMonicaLocalCategory
import takagi.ru.monica.lansync.DeviceRoomVaultMetadata
import takagi.ru.monica.bitwarden.crypto.BitwardenVaultSecrets
import takagi.ru.monica.bitwarden.crypto.BitwardenVaultSecrets.Field

import android.net.NetworkInfo
import android.widget.Toast
import com.thegrizzlylabs.sardineandroid.impl.OkHttpSardine
import kotlinx.coroutines.TimeoutCancellationException
import takagi.ru.monica.data.resolveOwnership
import takagi.ru.monica.data.model.TotpData
import okhttp3.OkHttpClient
import java.util.Currency
import java.util.concurrent.TimeUnit

import takagi.ru.monica.data.explicitPasswordGroupId
import android.content.Context
import android.net.Uri
import android.net.ConnectivityManager
import com.thegrizzlylabs.sardineandroid.Sardine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable

import takagi.ru.monica.R
import takagi.ru.monica.autofill_ng.AutofillPreferences
import takagi.ru.monica.bitwarden.api.BitwardenTransportBackup
import takagi.ru.monica.bitwarden.api.BitwardenTransportBackupCodec
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.PasswordHistoryEntry
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.data.PasswordHistoryManager
import takagi.ru.monica.data.BackupEncryptionFormat
import takagi.ru.monica.data.BackupPreferences
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.PasskeyEntry
import takagi.ru.monica.data.BackupReport
import takagi.ru.monica.data.RestoreReport
import takagi.ru.monica.data.ItemCounts
import takagi.ru.monica.data.FailedItem
import takagi.ru.monica.data.isLocalOnlyItem
import takagi.ru.monica.data.isMdbxOwned
import takagi.ru.monica.data.model.OtpType
import takagi.ru.monica.data.model.CardWalletDataCodec
import takagi.ru.monica.data.model.isEmpty
import takagi.ru.monica.passkey.PasskeyBackupPortabilityPolicy
import takagi.ru.monica.passkey.PasskeyPrivateKeyStore
import takagi.ru.monica.passkey.PasskeyPrivateKeySupport
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SecurityQuestionsBackupSnapshot
import takagi.ru.monica.steam.data.SteamAccountRepository
import takagi.ru.monica.steam.data.SteamDatabase
import takagi.ru.monica.steam.importer.SteamMaFileBackupCodec
import takagi.ru.monica.steam.importer.SteamMaFileParser
import takagi.ru.monica.steam.importer.SteamMaFilePayload
import takagi.ru.monica.util.TotpDataResolver
import takagi.ru.monica.util.CsvRecordStream
import takagi.ru.monica.util.CsvRecords
import takagi.ru.monica.util.DataExportImportManager
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import java.io.BufferedWriter
import java.io.OutputStreamWriter
import takagi.ru.monica.transfer.TransferPhase
import takagi.ru.monica.transfer.TransferProgress
import takagi.ru.monica.transfer.TransferProgressReporter

private class PasskeyBackupEncryptionRequiredException(message: String) :
    IllegalStateException(message)

private class SecurityQuestionsBackupEncryptionRequiredException(message: String) :
    IllegalStateException(message)

/**
 * 自定义字段备份数据结构
 */
@Serializable
data class CustomFieldBackupEntry(
    val title: String = "",
    val value: String = "",
    val isProtected: Boolean = false
)

@Serializable
private data class PasswordBackupEntry(
    val id: Long = 0,
    val title: String = "",
    val username: String = "",
    val password: String = "",
    val website: String = "",
    val notes: String = "",
    val isFavorite: Boolean = false,
    val sortOrder: Int = 0,
    val categoryId: Long? = null,
    val categoryName: String? = null,  // 
    val appPackageName: String = "",
    val appName: String = "",
    val email: String = "",
    val phone: String = "",
    val keepassDatabaseId: Long? = null,
    val keepassGroupPath: String? = null,
    val bitwardenVaultId: Long? = null,
    val bitwardenFolderId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val authenticatorKey: String = "",  // 
    val passkeyBindings: String = "",   // 
    val sshKeyData: String = "",
    val passwordGroupId: String? = null,
    // 
    val loginType: String = "PASSWORD",  // : PASSWORD 
    val ssoProvider: String = "",        // SSO: GOOGLE, APPLE, FACEBOOK 
    val ssoRefEntryId: Long? = null,     // 
    val customIconType: String = "NONE",
    val customIconValue: String? = null,
    val customIconUpdatedAt: Long = 0L,
    // WIFI 条目扩展元数据（JSON 序列化的 WifiData），仅 loginType=WIFI 时有值
    val wifiMetadata: String = "",
    // 
    val customFields: List<CustomFieldBackupEntry> = emptyList(),
    val boundNoteId: Long? = null,
    val addressLine: String = "",
    val city: String = "",
    val state: String = "",
    val zipCode: String = "",
    val country: String = "",
    val creditCardNumber: String = "",
    val creditCardHolder: String = "",
    val creditCardExpiry: String = "",
    val creditCardCVV: String = "",
    val isArchived: Boolean = false,
    val archivedAt: Long? = null

)

@Serializable
data class PasswordHistoryBackupEntry(
    val entryId: Long = 0,
    val password: String = "",
    val lastUsedAt: Long = System.currentTimeMillis()
)

@Serializable
private data class NoteBackupEntry(
    val id: Long = 0,
    val title: String = "",
    val notes: String = "",
    val itemData: String = "",
    val isFavorite: Boolean = false,
    val isArchived: Boolean = false,
    val archivedAt: Long? = null,
    val sortOrder: Int = 0,
    val imagePaths: String = "",
    val keepassDatabaseId: Long? = null,
    val keepassGroupPath: String? = null,
    val bitwardenVaultId: Long? = null,
    val bitwardenFolderId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val categoryName: String? = null,
    val localFolderUuid: String? = null
)

@Serializable
private data class CardWalletBackupEntry(
    val id: Long = 0,
    val itemType: String = "",
    val title: String = "",
    val itemData: String = "",
    val notes: String = "",
    val isFavorite: Boolean = false,
    val isArchived: Boolean = false,
    val archivedAt: Long? = null,
    val sortOrder: Int = 0,
    val imagePaths: String = "",
    val keepassDatabaseId: Long? = null,
    val keepassGroupPath: String? = null,
    val bitwardenVaultId: Long? = null,
    val bitwardenFolderId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val categoryName: String? = null
)

@Serializable
private data class PasskeyBackupEntry(
    val credentialId: String = "",
    val rpId: String = "",
    val rpName: String = "",
    val userId: String = "",
    val userName: String = "",
    val userDisplayName: String = "",
    val publicKeyAlgorithm: Int = -7,
    val publicKey: String = "",
    val privateKeyAlias: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val lastUsedAt: Long = System.currentTimeMillis(),
    val useCount: Int = 0,
    val iconUrl: String? = null,
    val isDiscoverable: Boolean = true,
    val isUserVerificationRequired: Boolean = true,
    val transports: String = "internal",
    val aaguid: String = "",
    val signCount: Long = 0,
    val backupEligible: Boolean? = null,
    val backupState: Boolean? = null,
    val notes: String = "",
    val boundPasswordId: Long? = null,
    val passkeyMode: String = PasskeyEntry.MODE_LEGACY,
    val categoryName: String? = null
)

@Serializable
private data class TotpBackupEntry(
    val id: Long = 0,
    val title: String = "",
    val itemData: String = "",
    val notes: String = "",
    val isFavorite: Boolean = false,
    val isArchived: Boolean = false,
    val archivedAt: Long? = null,
    val sortOrder: Int = 0,
    val imagePaths: String = "",
    val keepassDatabaseId: Long? = null,
    val keepassGroupPath: String? = null,
    val bitwardenVaultId: Long? = null,
    val bitwardenFolderId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val categoryName: String? = null
)

private data class SteamMaFileBackupEntry(
    val fileName: String,
    val content: String
)

@Serializable
private data class CategoryBackupEntry(
    val id: Long = 0,
    val name: String = "",
    val sortOrder: Int = 0
)


@Serializable
private data class TrashPasswordBackupEntry(
    val id: Long = 0,
    val title: String = "",
    val username: String = "",
    val password: String = "",
    val website: String = "",
    val notes: String = "",
    val isFavorite: Boolean = false,
    val categoryId: Long? = null,
    val categoryName: String? = null,
    val email: String = "",
    val phone: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val authenticatorKey: String = "",
    val passkeyBindings: String = "",
    val sshKeyData: String = "",
    val passwordGroupId: String? = null,
    val deletedAt: Long? = null,
    // 
    val loginType: String = "PASSWORD",
    val ssoProvider: String = "",
    val ssoRefEntryId: Long? = null,
    val customIconType: String = "NONE",
    val customIconValue: String? = null,
    val customIconUpdatedAt: Long = 0L,
    val sortOrder: Int = 0,
    val appPackageName: String = "",
    val appName: String = "",
    val boundNoteId: Long? = null,
    val addressLine: String = "",
    val city: String = "",
    val state: String = "",
    val zipCode: String = "",
    val country: String = "",
    val creditCardNumber: String = "",
    val creditCardHolder: String = "",
    val creditCardExpiry: String = "",
    val creditCardCVV: String = "",
    val isArchived: Boolean = false,
    val archivedAt: Long? = null,
    val wifiMetadata: String = ""
)

@Serializable
private data class TrashSecureItemBackupEntry(
    val id: Long = 0,
    val title: String = "",
    val itemType: String = "",
    val itemData: String = "",
    val notes: String = "",
    val isFavorite: Boolean = false,
    val isArchived: Boolean = false,
    val archivedAt: Long? = null,
    val imagePaths: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null,
    val categoryId: Long? = null
)

/**
 * 
 * 
 */
@Serializable
private data class CommonAccountTemplateBackupEntry(
    val id: String = "",
    val type: String = "",
    val title: String = "",
    val content: String = ""
)

@Serializable
private data class CommonAccountBackupEntry(
    val email: String = "",
    val phone: String = "",
    val username: String = "",
    val autoFillEnabled: Boolean = false,
    val billingAddress: String = "",
    val templates: List<CommonAccountTemplateBackupEntry> = emptyList()
)

/**
 * 
 * 
 */
@Serializable
private data class MonicaConfigBackupEntry(
    val serverUrl: String = "",
    val username: String = "",
    val encryptedPassword: String = "",  // 
    val enableEncryption: Boolean = false,
    val encryptedEncryptionPassword: String = "",  // 
    val autoBackupEnabled: Boolean = false,
    val blockedFieldSignatures: List<AutofillBlockedFieldBackupEntry> = emptyList(),
    val saveBlockedTargets: List<String> = emptyList(),
    val autofillBlacklistEnabled: Boolean? = null,
    val autofillBlacklistPackages: List<String>? = null,
    val bitwardenVaults: List<BitwardenVaultBackupEntry> = emptyList(),
)

@Serializable
private data class WebDavConnectionBackupEntry(
    val serverUrl: String = "",
    val username: String = "",
    val encryptedPassword: String = "",
    val enableEncryption: Boolean = false,
    val encryptedEncryptionPassword: String = "",
    val autoBackupEnabled: Boolean = false,
    val backupRetentionConfig: BackupRetentionConfig? = null,
    // 旧备份没有这两项：null 表示维持升级前的行为，即使用 Monica_Backups 子目录。
    val backupSubfolder: Boolean? = null,
    val backupSubfolderName: String? = null,
)

@Serializable
private data class AutofillBlockedFieldsBackupEntry(
    val blockedFieldSignatures: List<AutofillBlockedFieldBackupEntry> = emptyList(),
)

@Serializable
private data class AutofillBlockedFieldBackupEntry(
    val signatureKey: String = "",
    val packageName: String? = null,
    val webDomain: String? = null,
    val hints: List<String> = emptyList(),
    val blockedAt: Long = 0L,
)

@Serializable
private data class AutofillSaveBlockedTargetsBackupEntry(
    val blockedTargets: List<String> = emptyList(),
)

@Serializable
private data class AutofillBlacklistBackupEntry(
    val enabled: Boolean = true,
    val packages: List<String> = emptyList(),
)

@Serializable
private data class SecurityQuestionsBackupEntry(
    val question1Id: Int = -1,
    val question1Text: String? = null,
    val answer1Hash: String = "",
    val question2Id: Int = -1,
    val question2Text: String? = null,
    val answer2Hash: String = "",
)

@Serializable
private data class PageAdjustmentPasswordFieldVisibilityBackupEntry(
    val securityVerification: Boolean = true,
    val categoryAndNotes: Boolean = true,
    val appBinding: Boolean = true,
    val personalInfo: Boolean = true,
    val addressInfo: Boolean = true,
    val paymentInfo: Boolean = true,
)

@Serializable
private data class PageAdjustmentSettingsBackupEntry(
    val passwordListQuickFiltersEnabled: Boolean = false,
    val passwordListQuickFilterItems: List<String> = emptyList(),
    val passwordListCategoryQuickFiltersEnabled: Boolean = false,
    val passwordListQuickFoldersEnabled: Boolean = false,
    val passwordListQuickFolderStyle: String = "CLASSIC",
    val passwordListQuickFolderPathBannerEnabled: Boolean = false,
    val passwordListSystemBackToParentFolderEnabled: Boolean = false,
    val addButtonBehaviorMode: String = "DIRECT_PASSWORD",
    val addButtonMenuOrder: List<String> = emptyList(),
    val addButtonMenuEnabledActions: List<String> = emptyList(),
    val passwordPageAggregateEnabled: Boolean = false,
    val passwordPageVisibleContentTypes: List<String> = emptyList(),
    val categorySelectionUiMode: String = "DEFAULT",
    val colorSettingsVersion: Int = 0,
    val paletteAdjustments: Map<String, String>? = null,
    val oledPureBlackEnabled: Boolean = false,
    val colorScheme: String = "DEFAULT",
    val customPrimaryColor: Long = 0xFF6650A4L,
    val customSecondaryColor: Long = 0xFF625B71L,
    val customTertiaryColor: Long = 0xFF7D5260L,
    val customNeutralColor: Long = 0xFF605D66L,
    val customNeutralVariantColor: Long = 0xFF625B71L,
    val dockShortcuts: String? = null,
    val bottomNavSettingsVersion: Int = 0,
    val bottomNavOrder: List<String> = emptyList(),
    val bottomNavVisibilityVaultV2: Boolean = false,
    val bottomNavVisibilityPasswords: Boolean = true,
    val bottomNavVisibilityAuthenticator: Boolean = true,
    val bottomNavVisibilityCardWallet: Boolean = true,
    val bottomNavVisibilityGenerator: Boolean = false,
    val bottomNavVisibilityNotes: Boolean = false,
    val bottomNavVisibilitySend: Boolean = false,
    val bottomNavVisibilityPasskey: Boolean = true,
    val bottomNavVisibilitySteam: Boolean = false,
    val autoHideBottomNavWhenSingleTab: Boolean = false,
    val passwordListQuickAccessEnabled: Boolean = true,
    val passwordListTopModulesOrder: List<String> = emptyList(),
    val passwordCardDisplayMode: String = "SHOW_ALL",
    val passwordCardDisplayFields: List<String> = emptyList(),
    val passwordCardShowAuthenticator: Boolean = false,
    val passwordCardHideOtherContentWhenAuthenticator: Boolean = false,
    val stackCardMode: String = "AUTO",
    val walletStackLoopEnabled: Boolean = false,
    val passwordGroupMode: String = "smart",
    val passwordWebsiteStackMatchMode: String = "strict",
    val authenticatorCardDisplayFields: List<String> = emptyList(),
    val authenticatorCardHideCodeByDefault: Boolean = false,
    val authenticatorLayoutMode: String = takagi.ru.monica.data.AuthenticatorLayoutMode.STANDARD.name,
    val authenticatorSortMode: String = takagi.ru.monica.data.AuthenticatorSortMode.MANUAL.name,
    val vaultV2LayoutMode: String = takagi.ru.monica.data.VaultV2LayoutMode.CLASSIC.name,
    val vaultListSort: String = takagi.ru.monica.data.VaultListSort.TITLE_ASC.name,
    val autoFocusSearchOnStartup: Boolean = false,
    val vaultOverviewEnabled: Boolean = true,
    val vaultOverviewConfig: String = "{}",
    val validatorProgressBarStyle: String = "LINEAR",
    val validatorUnifiedProgressBar: String = "ENABLED",
    val validatorSmoothProgress: Boolean = true,
    val validatorVibrationEnabled: Boolean = true,
    val hapticFeedbackEnabled: Boolean = true,
    val hapticFeedbackStrength: Int = 1,
    val copyNextCodeWhenExpiring: Boolean = false,
    val securityAnalysisAutoEnabled: Boolean = false,
    val passwordDetailSecurityAnalysisEnabled: Boolean = true,
    val steamMiniProfileBackgroundEnabled: Boolean = false,
    val autofillKeepUnlocked: Boolean = false,
    val autofillAuthRequired: Boolean = true,
    val iconCardsEnabled: Boolean = true,
    val appLauncherIcon: String = "MODERN",
    val appLauncherLabel: String = "MONICA_PASS",
    val passwordPageIconEnabled: Boolean = true,
    val authenticatorPageIconEnabled: Boolean = true,
    val passkeyPageIconEnabled: Boolean = true,
    val unmatchedIconHandlingStrategy: String = "DEFAULT_ICON",
    val passwordFieldSettingsVersion: Int = 0,
    val passwordContentEditorEnabled: Boolean = false,
    val separateUsernameAccountEnabled: Boolean = false,
    val presetCustomFieldsJson: String = "[]",
    val passwordFieldVisibility: PageAdjustmentPasswordFieldVisibilityBackupEntry =
        PageAdjustmentPasswordFieldVisibilityBackupEntry(),
)

@Serializable
private data class BitwardenVaultBackupEntry(
    val id: Long = 0,
    val email: String = "",
    val userId: String? = null,
    val displayName: String? = null,
    val serverUrl: String = "",
    val identityUrl: String = "",
    val apiUrl: String = "",
    val eventsUrl: String? = null,
    val transport: BitwardenTransportBackup? = null,
    val encryptedAccessToken: String? = null,
    val encryptedRefreshToken: String? = null,
    val accessTokenExpiresAt: Long? = null,
    val encryptedMasterKey: String? = null,
    val encryptedEncKey: String? = null,
    val encryptedMacKey: String? = null,
    val kdfType: Int = 0,
    val kdfIterations: Int = 0,
    val kdfMemory: Int? = null,
    val kdfParallelism: Int? = null,
    val lastSyncAt: Long? = null,
    val lastFullSyncAt: Long? = null,
    val revisionDate: String? = null,
    val isDefault: Boolean = false,
    val isConnected: Boolean = false,
    val syncEnabled: Boolean = true,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

@Serializable
private data class BitwardenVaultsBackupEntry(
    val vaults: List<BitwardenVaultBackupEntry> = emptyList(),
)

/**
 * 
 * 
 */
@Serializable
private data class KeePassDatabaseBackupEntry(
    val id: Long = 0,
    val name: String = "",
    val description: String = "",
    val originalStorageLocation: String = "INTERNAL",  // INTERNAL 
    val originalFilePath: String = "",  // 
    val isDefault: Boolean = false,
    val lastSyncTime: Long? = null,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val keyFileName: String? = null,
    val keyFileFingerprint: String? = null,
    val keyFileEntryName: String? = null,
)

private class KeePassKeyFileBackupEncryptionRequiredException(message: String) : Exception(message)
private class KeePassKeyFileBackupUnavailableException(message: String, cause: Throwable? = null) : Exception(message, cause)

internal object KeePassBackupEntryPolicy {
    enum class Kind {
        METADATA,
        KEY_FILE,
        DATABASE,
    }

    data class Entry(
        val databaseId: Long,
        val kind: Kind,
    )

    data class RestoreSetValidation(
        val canRestore: Boolean,
        val useKeyFile: Boolean = false,
        val warning: String? = null,
    )

    private val metadataName = Regex("^keepass_(\\d+)_meta\\.json$", RegexOption.IGNORE_CASE)
    private val keyFileName = Regex("^keepass_(\\d+)\\.key$", RegexOption.IGNORE_CASE)
    private val databaseName = Regex("^keepass_(\\d+)\\.kdbx$", RegexOption.IGNORE_CASE)

    fun parse(path: String): Entry? {
        val normalized = path.replace('\\', '/').trim('/')
        val segments = normalized.split('/')
        val keepassIndex = segments.indexOfLast { it.equals("keepass", ignoreCase = true) }
        if (keepassIndex < 0 || keepassIndex != segments.lastIndex - 1) return null
        val name = segments.last()

        fun match(regex: Regex, kind: Kind): Entry? {
            val id = regex.matchEntire(name)?.groupValues?.getOrNull(1)?.toLongOrNull()
                ?: return null
            return Entry(databaseId = id, kind = kind)
        }

        return match(metadataName, Kind.METADATA)
            ?: match(keyFileName, Kind.KEY_FILE)
            ?: match(databaseName, Kind.DATABASE)
    }

    fun requiresEncryptedBackup(
        hasInternalKeyFileCopy: Boolean,
        backupEncrypted: Boolean,
    ): Boolean = hasInternalKeyFileCopy && !backupEncrypted

    fun validateRestoreSet(
        strings: StringResolver,
        databaseId: Long,
        hasMetadata: Boolean,
        hasDatabase: Boolean,
        declaredKeyEntryName: String?,
        hasKeyFile: Boolean,
        backupEncrypted: Boolean,
    ): RestoreSetValidation {
        if (!hasMetadata) {
            return RestoreSetValidation(false, warning = strings.get(R.string.backup_keepass_metadata_missing))
        }
        if (!hasDatabase) {
            return RestoreSetValidation(false, warning = strings.get(R.string.keepass_operation_database_file_missing))
        }

        val declaredKey = declaredKeyEntryName
            ?.takeIf { it.isNotBlank() }
            ?.let(::parse)
        if (!declaredKeyEntryName.isNullOrBlank() &&
            (declaredKey == null ||
                declaredKey.kind != Kind.KEY_FILE ||
                declaredKey.databaseId != databaseId)
        ) {
            return RestoreSetValidation(false, warning = strings.get(R.string.backup_keepass_key_declaration_invalid))
        }

        if (declaredKey != null) {
            if (!backupEncrypted) {
                return RestoreSetValidation(false, warning = strings.get(R.string.backup_keepass_key_encryption_required))
            }
            if (!hasKeyFile) {
                return RestoreSetValidation(false, warning = strings.get(R.string.backup_keepass_key_missing))
            }
            return RestoreSetValidation(true, useKeyFile = true)
        }

        return RestoreSetValidation(
            canRestore = true,
            useKeyFile = false,
            warning = if (hasKeyFile) strings.get(R.string.backup_keepass_undeclared_key) else null,
        )
    }
}

/**
 * WebDAV 
 * 
 */
class WebDavHelper(
    private val context: Context
) {
    private val strings = AppLocaleStringResolver(context)
    private var sardine: Sardine? = null
    private var serverUrl: String = ""
    private var username: String = ""
    private var password: String = ""
    private val securityManager = SecurityManager(context)
    
    // 
    private val backupLock = java.util.concurrent.atomic.AtomicBoolean(false)
    
    /**
     * 
     */
    fun isBackupInProgress(): Boolean = backupLock.get()
    
    companion object {
        private const val PREFS_NAME = "webdav_config"
        private const val KEY_SERVER_URL = "server_url"
        private const val KEY_USERNAME = "username"
        private const val KEY_PASSWORD = "password"
        private const val KEY_ENABLE_ENCRYPTION = "enable_encryption"
        private const val KEY_ENCRYPTION_PASSWORD = "encryption_password"
        private const val LEGACY_WEBDAV_BACKUP_FALLBACK_KEY = "Monica_WebDAV_Config_Key"
        private const val SECURE_KEY_SERVER_URL = "webdav_secure_server_url"
        private const val SECURE_KEY_USERNAME = "webdav_secure_username"
        private const val SECURE_KEY_PASSWORD = "webdav_secure_password"
        private const val SECURE_KEY_ENCRYPTION_PASSWORD = "webdav_secure_encryption_password"
        private const val KEY_AUTO_BACKUP_ENABLED = "auto_backup_enabled"
        private const val KEY_LAST_BACKUP_TIME = "last_backup_time"
        private const val KEY_CHANGE_TRIGGERED_ENABLED = "change_triggered_backup_enabled"
        private const val KEY_CHANGE_QUIET_MINUTES = "change_triggered_quiet_minutes"
        private const val KEY_CHANGE_MIN_INTERVAL_MINUTES = "change_triggered_min_interval_minutes"
        private const val KEY_BACKUP_RETENTION_ENABLED = "backup_retention_enabled"
        private const val KEY_BACKUP_RETENTION_MAX_BACKUPS = "backup_retention_max_backups"

        /** 静默时长默认值：连续录入多条时合并为一次上传。 */
        const val DEFAULT_QUIET_MINUTES = 2

        /**
         * 两次改动触发的上传之间的最小间隔。
         *
         * 每次备份都是全量 ZIP 重传，没有增量；持续编辑时若不设下限会反复整包上传。
         */
        const val DEFAULT_MIN_INTERVAL_MINUTES = 15

        val QUIET_MINUTES_RANGE = 1..30
        val MIN_INTERVAL_MINUTES_RANGE = 0..240
        private const val PASSWORD_META_MARKER = "[MonicaMeta]"
        private const val PERMANENT_SUFFIX = "_permanent"        
        // Backup preferences keys
        private const val KEY_BACKUP_INCLUDE_PASSWORDS = "backup_include_passwords"
        private const val KEY_BACKUP_INCLUDE_AUTHENTICATORS = "backup_include_authenticators"
        private const val KEY_BACKUP_INCLUDE_DOCUMENTS = "backup_include_documents"
        private const val KEY_BACKUP_INCLUDE_BANK_CARDS = "backup_include_bank_cards"
        private const val KEY_BACKUP_INCLUDE_PASSKEYS = "backup_include_passkeys"
        private const val KEY_BACKUP_INCLUDE_GENERATOR_HISTORY = "backup_include_generator_history"
        private const val KEY_BACKUP_INCLUDE_IMAGES = "backup_include_images"
        private const val KEY_BACKUP_INCLUDE_NOTES = "backup_include_notes"
        private const val KEY_BACKUP_INCLUDE_TRASH = "backup_include_trash"
        private const val KEY_BACKUP_INCLUDE_TRASH_AND_HISTORY = "backup_include_trash_and_history"
        private const val KEY_BACKUP_INCLUDE_WEBDAV_CONFIG = "backup_include_webdav_config"
        private const val KEY_BACKUP_INCLUDE_LOCAL_KEEPASS = "backup_include_local_keepass"
        private const val KEY_BACKUP_ENCRYPTION_FORMAT = "backup_encryption_format"
        private const val KEY_BACKUP_SUBFOLDER_ENABLED = "backup_subfolder_enabled"
        private const val KEY_BACKUP_SUBFOLDER_NAME = "backup_subfolder_name"
        private const val STEAM_MAFILE_BACKUP_DIR = "steam/mafiles"
        private const val STEAM_MAFILE_BACKUP_TYPE = "Steam maFile"

        internal fun savedServerAddress(context: Context): String? =
            SecurityManager(context).getProtectedString(SECURE_KEY_SERVER_URL)?.takeIf { it.isNotBlank() }
                ?: context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_SERVER_URL, null)
    }
    
    // 
    private var enableEncryption: Boolean = false
    private var encryptionPassword: String = ""
    private var backupSubfolderEnabled: Boolean = true
    private var backupSubfolderName: String = takagi.ru.monica.webdav.WebDavUrlBuilder.DEFAULT_BACKUP_FOLDER
    
    init {
        // 
        loadConfig()
    }

    private fun sanitizeSecureExportItemForMonicaRestore(
        item: DataExportImportManager.ExportItem,
        sourceFileName: String? = null
    ): DataExportImportManager.ExportItem {
        val normalizedItemType = SecureItemRestoreTypeResolver.resolve(
            rawType = item.itemType,
            itemData = item.itemData,
            sourceFileName = sourceFileName
        )?.name ?: item.itemType.trim()
        return item.copy(
            itemType = normalizedItemType,
            keepassDatabaseId = null,
            keepassGroupPath = null,
            bitwardenVaultId = null,
            bitwardenFolderId = null
        )
    }

    private fun PageAdjustmentSettingsSnapshot.toBackupEntry(): PageAdjustmentSettingsBackupEntry {
        return PageAdjustmentSettingsBackupEntry(
            passwordListQuickFiltersEnabled = passwordListQuickFiltersEnabled,
            passwordListQuickFilterItems = passwordListQuickFilterItems,
            passwordListCategoryQuickFiltersEnabled = passwordListCategoryQuickFiltersEnabled,
            passwordListQuickFoldersEnabled = passwordListQuickFoldersEnabled,
            passwordListQuickFolderStyle = passwordListQuickFolderStyle,
            passwordListQuickFolderPathBannerEnabled = passwordListQuickFolderPathBannerEnabled,
            passwordListSystemBackToParentFolderEnabled = passwordListSystemBackToParentFolderEnabled,
            addButtonBehaviorMode = addButtonBehaviorMode,
            addButtonMenuOrder = addButtonMenuOrder,
            addButtonMenuEnabledActions = addButtonMenuEnabledActions,
            passwordPageAggregateEnabled = passwordPageAggregateEnabled,
            passwordPageVisibleContentTypes = passwordPageVisibleContentTypes,
            categorySelectionUiMode = categorySelectionUiMode,
            colorSettingsVersion = colorSettingsVersion,
            oledPureBlackEnabled = oledPureBlackEnabled,
            colorScheme = colorScheme,
            customPrimaryColor = customPrimaryColor,
            customSecondaryColor = customSecondaryColor,
            customTertiaryColor = customTertiaryColor,
            customNeutralColor = customNeutralColor,
            customNeutralVariantColor = customNeutralVariantColor,
            paletteAdjustments = paletteAdjustments,
            dockShortcuts = dockShortcuts,
            bottomNavSettingsVersion = bottomNavSettingsVersion,
            bottomNavOrder = bottomNavOrder,
            bottomNavVisibilityVaultV2 = bottomNavVisibilityVaultV2,
            bottomNavVisibilityPasswords = bottomNavVisibilityPasswords,
            bottomNavVisibilityAuthenticator = bottomNavVisibilityAuthenticator,
            bottomNavVisibilityCardWallet = bottomNavVisibilityCardWallet,
            bottomNavVisibilityGenerator = bottomNavVisibilityGenerator,
            bottomNavVisibilityNotes = bottomNavVisibilityNotes,
            bottomNavVisibilitySend = bottomNavVisibilitySend,
            bottomNavVisibilityPasskey = bottomNavVisibilityPasskey,
            bottomNavVisibilitySteam = bottomNavVisibilitySteam,
            autoHideBottomNavWhenSingleTab = autoHideBottomNavWhenSingleTab,
            passwordListQuickAccessEnabled = passwordListQuickAccessEnabled,
            passwordListTopModulesOrder = passwordListTopModulesOrder,
            passwordCardDisplayMode = passwordCardDisplayMode,
            passwordCardDisplayFields = passwordCardDisplayFields,
            passwordCardShowAuthenticator = passwordCardShowAuthenticator,
            passwordCardHideOtherContentWhenAuthenticator = passwordCardHideOtherContentWhenAuthenticator,
            stackCardMode = stackCardMode,
            walletStackLoopEnabled = walletStackLoopEnabled,
            passwordGroupMode = passwordGroupMode,
            passwordWebsiteStackMatchMode = passwordWebsiteStackMatchMode,
            authenticatorCardDisplayFields = authenticatorCardDisplayFields,
            authenticatorCardHideCodeByDefault = authenticatorCardHideCodeByDefault,
            authenticatorLayoutMode = authenticatorLayoutMode,
            authenticatorSortMode = authenticatorSortMode,
            vaultV2LayoutMode = vaultV2LayoutMode,
            vaultListSort = vaultListSort,
            autoFocusSearchOnStartup = autoFocusSearchOnStartup,
            vaultOverviewEnabled = vaultOverviewEnabled,
            vaultOverviewConfig = vaultOverviewConfig,
            validatorProgressBarStyle = validatorProgressBarStyle,
            validatorUnifiedProgressBar = validatorUnifiedProgressBar,
            validatorSmoothProgress = validatorSmoothProgress,
            validatorVibrationEnabled = validatorVibrationEnabled,
            hapticFeedbackEnabled = hapticFeedbackEnabled,
            hapticFeedbackStrength = hapticFeedbackStrength.coerceIn(1, 2),
            copyNextCodeWhenExpiring = copyNextCodeWhenExpiring,
            securityAnalysisAutoEnabled = securityAnalysisAutoEnabled,
            passwordDetailSecurityAnalysisEnabled = passwordDetailSecurityAnalysisEnabled,
            steamMiniProfileBackgroundEnabled = steamMiniProfileBackgroundEnabled,
            autofillKeepUnlocked = autofillKeepUnlocked,
            autofillAuthRequired = autofillAuthRequired,
            iconCardsEnabled = iconCardsEnabled,
            appLauncherIcon = appLauncherIcon,
            appLauncherLabel = appLauncherLabel,
            passwordPageIconEnabled = passwordPageIconEnabled,
            authenticatorPageIconEnabled = authenticatorPageIconEnabled,
            passkeyPageIconEnabled = passkeyPageIconEnabled,
            unmatchedIconHandlingStrategy = unmatchedIconHandlingStrategy,
            passwordFieldSettingsVersion = passwordFieldSettingsVersion,
            passwordContentEditorEnabled = passwordContentEditorEnabled,
            separateUsernameAccountEnabled = separateUsernameAccountEnabled,
            presetCustomFieldsJson = presetCustomFieldsJson,
            passwordFieldVisibility = PageAdjustmentPasswordFieldVisibilityBackupEntry(
                securityVerification = passwordFieldVisibility.securityVerification,
                categoryAndNotes = passwordFieldVisibility.categoryAndNotes,
                appBinding = passwordFieldVisibility.appBinding,
                personalInfo = passwordFieldVisibility.personalInfo,
                addressInfo = passwordFieldVisibility.addressInfo,
                paymentInfo = passwordFieldVisibility.paymentInfo,
            ),
        )
    }

    private suspend fun writeCommonAccountBackup(
        zipOut: ZipOutputStream,
        cacheBackupDir: File,
        warnings: MutableList<String>,
    ) {
        try {
            val commonAccountPreferences = takagi.ru.monica.data.CommonAccountPreferences(context)
            val commonInfo = commonAccountPreferences.commonAccountInfo.first()
            val commonTemplates = commonAccountPreferences.templatesFlow.first()

            if (commonInfo.hasAnyInfo() || commonInfo.autoFillEnabled || commonTemplates.isNotEmpty()) {
                val templateBackups = commonTemplates.map { template ->
                    CommonAccountTemplateBackupEntry(
                        id = template.id,
                        type = template.type,
                        title = "",
                        content = template.content
                    )
                }
                val commonAccountBackup = CommonAccountBackupEntry(
                    email = commonInfo.email,
                    phone = commonInfo.phone,
                    username = commonInfo.username,
                    autoFillEnabled = commonInfo.autoFillEnabled,
                    billingAddress = CardWalletDataCodec.encodeBillingAddress(commonInfo.billingAddress),
                    templates = templateBackups
                )
                val json = Json { prettyPrint = false }
                val monicaConfigDir = File(cacheBackupDir, "monica_config").apply { mkdirs() }
                val commonAccountFile = File(monicaConfigDir, "common_account.json")
                commonAccountFile.writeText(
                    json.encodeToString(CommonAccountBackupEntry.serializer(), commonAccountBackup),
                    Charsets.UTF_8
                )
                addFileToZip(zipOut, commonAccountFile, "monica_config/${commonAccountFile.name}")
                commonAccountFile.delete()
                android.util.Log.d("WebDavHelper", "Backup common account info (templates=${templateBackups.size})")
            } else {
                // no-op
            }
        } catch (e: Exception) {
            android.util.Log.w("WebDavHelper", "Failed to backup common account info: ${e.message}")
            warnings.add(strings.get(R.string.backup_report_backup_failed, strings.get(R.string.backup_component_common_accounts), e.message ?: strings.get(R.string.import_data_unknown_error)))
        }
    }

    /** Adds only portable configuration; database records still come from the selected source. */
    internal suspend fun writeFileExportConfiguration(zipOut: ZipOutputStream, password: String?) {
        require(!password.isNullOrEmpty()) { strings.get(R.string.zip_config_encryption_required) }
        val temporary = BackupTemporaryFiles.create(context.cacheDir)
        val directory = temporary.directory
        val warnings = mutableListOf<String>()
        try {
            writeCommonAccountBackup(zipOut, directory, warnings)
            writePortableAppSettingsBackup(zipOut, directory, password, warnings)
            writeConnectionConfigBackup(zipOut, directory, password, warnings)
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            // Do not report a complete local export if any selected configuration was omitted.
            check(warnings.isEmpty()) { strings.get(R.string.zip_config_backup_failed) }
        } finally {
            temporary.close()
        }
    }

    private suspend fun writePortableAppSettingsBackup(
        zipOut: ZipOutputStream,
        cacheBackupDir: File,
        backupEncryptPassword: String?,
        warnings: MutableList<String>,
    ) {
        try {
            val json = Json { prettyPrint = false }
            val monicaConfigDir = File(cacheBackupDir, "monica_config").apply { mkdirs() }
            val pageAdjustmentSettingsFile = File(monicaConfigDir, "page_adjustment_settings.json")
            pageAdjustmentSettingsFile.writeText(
                json.encodeToString(
                    PageAdjustmentSettingsBackupEntry.serializer(),
                    SettingsManager(context).exportPageAdjustmentSettings().toBackupEntry(),
                ),
                Charsets.UTF_8,
            )
            addFileToZip(
                zipOut,
                pageAdjustmentSettingsFile,
                "monica_config/${pageAdjustmentSettingsFile.name}",
            )
            pageAdjustmentSettingsFile.delete()

            val securityQuestionsSnapshot = securityManager.exportSecurityQuestionsForBackup()
            if (securityQuestionsSnapshot != null && backupEncryptPassword == null) {
                throw SecurityQuestionsBackupEncryptionRequiredException(
                    strings.get(R.string.backup_security_answers_encrypted_only)
                )
            }
            securityQuestionsSnapshot?.let { snapshot ->
                val securityQuestionsFile = File(monicaConfigDir, "security_questions.json")
                securityQuestionsFile.writeText(
                    json.encodeToString(
                        SecurityQuestionsBackupEntry.serializer(),
                        snapshot.toBackupEntry(),
                    ),
                    Charsets.UTF_8,
                )
                addFileToZip(
                    zipOut,
                    securityQuestionsFile,
                    "monica_config/${securityQuestionsFile.name}",
                )
                securityQuestionsFile.delete()
            }
            android.util.Log.d(
                "WebDavHelper",
                "Backup portable app settings (pageAdjustmentSettings=true, securityQuestions=${securityQuestionsSnapshot != null})",
            )
        } catch (e: SecurityQuestionsBackupEncryptionRequiredException) {
            android.util.Log.w("WebDavHelper", e.message.orEmpty())
            warnings.add(e.message.orEmpty())
        } catch (e: Exception) {
            android.util.Log.w("WebDavHelper", "Failed to backup portable app settings: ${e.message}")
            warnings.add(strings.get(R.string.backup_report_backup_failed, strings.get(R.string.backup_component_settings), e.message ?: strings.get(R.string.import_data_unknown_error)))
        }
    }

    private fun SecurityQuestionsBackupSnapshot.toBackupEntry(): SecurityQuestionsBackupEntry {
        return SecurityQuestionsBackupEntry(
            question1Id = question1Id,
            question1Text = question1Text,
            answer1Hash = answer1Hash,
            question2Id = question2Id,
            question2Text = question2Text,
            answer2Hash = answer2Hash,
        )
    }

    private suspend fun writeConnectionConfigBackup(
        zipOut: ZipOutputStream,
        cacheBackupDir: File,
        backupEncryptPassword: String?,
        warnings: MutableList<String>,
    ): Boolean {
        var credentialsSkipped = false
        try {
            val autofillPreferences = AutofillPreferences(context)
            val blockedFieldSignatures = autofillPreferences.blockedFieldSignatureRecords.first()
                .map { record ->
                    AutofillBlockedFieldBackupEntry(
                        signatureKey = record.signatureKey,
                        packageName = record.packageName,
                        webDomain = record.webDomain,
                        hints = record.hints,
                        blockedAt = record.blockedAt,
                    )
                }
            val saveBlockedTargets = autofillPreferences.saveBlockedTargetRecords.first()
                .map { it.key }
                .distinct()
            val autofillBlacklistEnabled = autofillPreferences.isBlacklistEnabled.first()
            val autofillBlacklistPackages = autofillPreferences.blacklistPackages.first()
                .mapNotNull { it.trim().takeIf { packageName -> packageName.isNotBlank() } }
                .distinct()
                .sorted()
            val bitwardenVaults = PasswordDatabase.getDatabase(context)
                .bitwardenVaultDao()
                .getAllVaults()

            if (backupEncryptPassword.isNullOrEmpty()) {
                warnings.add(strings.get(R.string.backup_credentials_skipped))
                credentialsSkipped = true
            }

            val encryptedWebDavPassword = backupEncryptPassword?.let {
                EncryptionHelper.encryptString(password, it, strings)
            } ?: ""
            val encryptedEncPassword = if (
                backupEncryptPassword != null &&
                enableEncryption &&
                encryptionPassword.isNotEmpty()
            ) {
                EncryptionHelper.encryptString(encryptionPassword, backupEncryptPassword, strings)
            } else {
                ""
            }
            val bitwardenRepository = takagi.ru.monica.bitwarden.repository.BitwardenRepository.getInstance(context)
            // A partial unencrypted connection record cannot carry the required transport policy.
            // Keep the existing skipped-credentials warning and omit Bitwarden configuration entirely.
            val bitwardenVaultBackups = if (backupEncryptPassword.isNullOrEmpty()) emptyList() else bitwardenVaults.map { vault ->
                bitwardenRepository.withVaultTransportForBackup(vault.id) { current, environment ->
                    val secrets = BitwardenVaultSecrets(securityManager)
                    fun backup(field: Field, stored: String?) = encryptSensitiveBackupValue(
                        secrets.forBackup(current.id, field, stored), backupEncryptPassword)
                    BitwardenVaultBackupEntry(
                        email = current.email,
                        userId = current.userId,
                        displayName = current.displayName,
                        serverUrl = environment.base.toString(),
                        identityUrl = environment.identity.toString(),
                        apiUrl = environment.api.toString(),
                        eventsUrl = current.eventsUrl,
                        transport = BitwardenTransportBackupCodec.seal(current, environment, backupEncryptPassword, strings),
                        encryptedAccessToken = backup(Field.ACCESS, current.encryptedAccessToken),
                        encryptedRefreshToken = backup(Field.REFRESH, current.encryptedRefreshToken),
                        accessTokenExpiresAt = current.accessTokenExpiresAt,
                        encryptedMasterKey = backup(Field.MASTER, current.encryptedMasterKey),
                        encryptedEncKey = backup(Field.ENC, current.encryptedEncKey),
                        encryptedMacKey = backup(Field.MAC, current.encryptedMacKey),
                        kdfType = current.kdfType,
                        kdfIterations = current.kdfIterations,
                        kdfMemory = current.kdfMemory,
                        kdfParallelism = current.kdfParallelism,
                        lastSyncAt = current.lastSyncAt,
                        lastFullSyncAt = current.lastFullSyncAt,
                        revisionDate = current.revisionDate,
                        isDefault = current.isDefault,
                        isConnected = current.isConnected,
                        syncEnabled = current.syncEnabled,
                        createdAt = current.createdAt,
                        updatedAt = current.updatedAt,
                    )
                }
            }

            val json = Json { prettyPrint = false }
            val monicaConfigDir = File(cacheBackupDir, "monica_config").apply { mkdirs() }
            val webDavConnectionFile = File(monicaConfigDir, "webdav_connection.json")
            webDavConnectionFile.writeText(
                json.encodeToString(
                    WebDavConnectionBackupEntry.serializer(),
                    WebDavConnectionBackupEntry(
                        serverUrl = serverUrl,
                        username = username,
                        encryptedPassword = encryptedWebDavPassword,
                        enableEncryption = enableEncryption,
                        encryptedEncryptionPassword = encryptedEncPassword,
                        autoBackupEnabled = isAutoBackupEnabled(),
                        backupRetentionConfig = getBackupRetentionConfig(),
                        backupSubfolder = backupSubfolderEnabled,
                        backupSubfolderName = backupSubfolderName,
                    ),
                ),
                Charsets.UTF_8,
            )
            addFileToZip(
                zipOut,
                webDavConnectionFile,
                "monica_config/${webDavConnectionFile.name}",
            )
            webDavConnectionFile.delete()

            val autofillBlockedFieldsFile = File(monicaConfigDir, "autofill_blocked_fields.json")
            autofillBlockedFieldsFile.writeText(
                json.encodeToString(
                    AutofillBlockedFieldsBackupEntry.serializer(),
                    AutofillBlockedFieldsBackupEntry(blockedFieldSignatures),
                ),
                Charsets.UTF_8,
            )
            addFileToZip(
                zipOut,
                autofillBlockedFieldsFile,
                "monica_config/${autofillBlockedFieldsFile.name}",
            )
            autofillBlockedFieldsFile.delete()

            val autofillSaveBlockedTargetsFile = File(monicaConfigDir, "autofill_save_blocked_targets.json")
            autofillSaveBlockedTargetsFile.writeText(
                json.encodeToString(
                    AutofillSaveBlockedTargetsBackupEntry.serializer(),
                    AutofillSaveBlockedTargetsBackupEntry(saveBlockedTargets),
                ),
                Charsets.UTF_8,
            )
            addFileToZip(
                zipOut,
                autofillSaveBlockedTargetsFile,
                "monica_config/${autofillSaveBlockedTargetsFile.name}",
            )
            autofillSaveBlockedTargetsFile.delete()

            val autofillBlacklistFile = File(monicaConfigDir, "autofill_blacklist.json")
            autofillBlacklistFile.writeText(
                json.encodeToString(
                    AutofillBlacklistBackupEntry.serializer(),
                    AutofillBlacklistBackupEntry(
                        enabled = autofillBlacklistEnabled,
                        packages = autofillBlacklistPackages,
                    ),
                ),
                Charsets.UTF_8,
            )
            addFileToZip(
                zipOut,
                autofillBlacklistFile,
                "monica_config/${autofillBlacklistFile.name}",
            )
            autofillBlacklistFile.delete()
            if (bitwardenVaultBackups.isNotEmpty()) {
                val bitwardenVaultsFile = File(monicaConfigDir, "bitwarden_vaults.json")
                bitwardenVaultsFile.writeText(
                    json.encodeToString(
                        BitwardenVaultsBackupEntry.serializer(),
                        BitwardenVaultsBackupEntry(bitwardenVaultBackups),
                    ),
                    Charsets.UTF_8,
                )
                addFileToZip(
                    zipOut,
                    bitwardenVaultsFile,
                    "monica_config/${bitwardenVaultsFile.name}",
                )
                bitwardenVaultsFile.delete()
            }
            android.util.Log.d(
                "WebDavHelper",
                "Backup connection config (server: $serverUrl, blockedFields=${blockedFieldSignatures.size}, saveBlockedTargets=${saveBlockedTargets.size}, blacklistPackages=${autofillBlacklistPackages.size}, bitwardenVaults=${bitwardenVaultBackups.size})",
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("WebDavHelper", "Failed to backup connection config: ${e.message}")
            warnings.add(strings.get(R.string.backup_report_backup_failed, strings.get(R.string.backup_component_connections), e.message ?: strings.get(R.string.import_data_unknown_error)))
        }
        return credentialsSkipped
    }

    private fun isLocalSecureItem(item: SecureItem): Boolean {
        return item.isLocalOnlyItem()
    }

    private fun restorePasswordAsMonicaLocal(backup: PasswordBackupEntry): PasswordEntry {
        val normalizedIconValue = normalizeBackupIconValue(backup.customIconType, backup.customIconValue)
        return PasswordEntry(
            id = backup.id,
            title = backup.title,
            username = backup.username,
            password = backup.password,
            website = backup.website,
            notes = backup.notes,
            isFavorite = backup.isFavorite,
            sortOrder = backup.sortOrder,
            appPackageName = backup.appPackageName,
            appName = backup.appName,
            categoryId = null,
            email = backup.email,
            phone = backup.phone,
            keepassDatabaseId = null,
            keepassGroupPath = null,
            keepassEntryUuid = null,
            keepassGroupUuid = null,
            bitwardenVaultId = null,
            bitwardenCipherId = null,
            bitwardenFolderId = null,
            bitwardenRevisionDate = null,
            bitwardenLocalModified = false,
            createdAt = Date(backup.createdAt),
            updatedAt = Date(backup.updatedAt),
            authenticatorKey = backup.authenticatorKey,
            passkeyBindings = backup.passkeyBindings,
            sshKeyData = backup.sshKeyData,
            passwordGroupId = backup.passwordGroupId,
            loginType = backup.loginType,
            ssoProvider = backup.ssoProvider,
            ssoRefEntryId = backup.ssoRefEntryId,
            customIconType = backup.customIconType,
            customIconValue = normalizedIconValue,
            customIconUpdatedAt = backup.customIconUpdatedAt,
            wifiMetadata = backup.wifiMetadata,
            boundNoteId = backup.boundNoteId, addressLine = backup.addressLine,
            city = backup.city, state = backup.state, zipCode = backup.zipCode, country = backup.country,
            creditCardNumber = backup.creditCardNumber, creditCardHolder = backup.creditCardHolder,
            creditCardExpiry = backup.creditCardExpiry, creditCardCVV = backup.creditCardCVV,
            isArchived = backup.isArchived, archivedAt = backup.archivedAt?.let(::Date)
        )
    }

    private fun restoreSecureItemAsMonicaLocal(
        sourceId: Long,
        itemType: ItemType,
        title: String,
        itemData: String,
        notes: String,
        isFavorite: Boolean,
        sortOrder: Int,
        imagePaths: String,
        createdAt: Long,
        updatedAt: Long,
        isArchived: Boolean = false,
        archivedAt: Long? = null,
    ): DataExportImportManager.ExportItem {
        return DataExportImportManager.ExportItem(
            // Used only to remap attachments and links. The applier allocates a new local ID.
            id = sourceId,
            itemType = itemType.name,
            title = title,
            itemData = itemData,
            notes = notes,
            isFavorite = isFavorite,
            sortOrder = sortOrder,
            isArchived = isArchived,
            archivedAt = archivedAt,
            imagePaths = imagePaths,
            createdAt = createdAt,
            updatedAt = updatedAt,
            categoryId = null,
            keepassDatabaseId = null,
            keepassGroupPath = null,
            bitwardenVaultId = null,
            bitwardenFolderId = null
        )
    }
    
    /**
     * 
     */
    fun configure(
        url: String,
        user: String,
        pass: String,
        useSubfolder: Boolean = true,
        folderName: String = takagi.ru.monica.webdav.WebDavUrlBuilder.DEFAULT_BACKUP_FOLDER,
    ) {
        val normalizedUrl = normalizeServerUrl(url)
        val normalizedUser = user.trim()
        val requestedFolder = folderName.trim()
        val folder = requestedFolder
            .takeIf(takagi.ru.monica.webdav.WebDavUrlBuilder::isValidBackupFolderName)
            ?: takagi.ru.monica.webdav.WebDavUrlBuilder.DEFAULT_BACKUP_FOLDER.also {
                if (requestedFolder.isNotEmpty()) {
                    android.util.Log.w("WebDavHelper", "Invalid backup folder name; using the default")
                }
            }
        val client = createSardineClient(normalizedUrl, normalizedUser, pass)
        saveConfig(normalizedUrl, normalizedUser, pass, useSubfolder, folder)
        serverUrl = normalizedUrl
        username = normalizedUser
        password = pass
        backupSubfolderEnabled = useSubfolder
        backupSubfolderName = folder
        sardine = client
    }

    private fun applyCredentialsIfPresent() {
        // 凭据已由 PreemptiveBasicAuthInterceptor 预置到每个请求，
        // 这里保留空实现以兼容历史调用点。
    }
    
    /**
     * 
     */
    private fun saveConfig(
        serverUrl: String = this.serverUrl,
        username: String = this.username,
        password: String = this.password,
        backupSubfolderEnabled: Boolean = this.backupSubfolderEnabled,
        backupSubfolderName: String = this.backupSubfolderName,
    ) {
        // Keep the old configuration until all protected fields are committed together.
        securityManager.putProtectedStrings(mapOf(
            SECURE_KEY_SERVER_URL to serverUrl.ifBlank { null },
            SECURE_KEY_USERNAME to username.ifBlank { null },
            SECURE_KEY_PASSWORD to password.ifBlank { null },
            SECURE_KEY_ENCRYPTION_PASSWORD to encryptionPassword.ifBlank { null }
        ))
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().apply {
            putBoolean(KEY_ENABLE_ENCRYPTION, enableEncryption)
            putBoolean(KEY_BACKUP_SUBFOLDER_ENABLED, backupSubfolderEnabled)
            putString(KEY_BACKUP_SUBFOLDER_NAME, backupSubfolderName)
            remove(KEY_SERVER_URL)
            remove(KEY_USERNAME)
            remove(KEY_PASSWORD)
            remove(KEY_ENCRYPTION_PASSWORD)
            apply()
        }
    }
    
    /**
     * 
     */
    private fun loadConfig() {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        migrateLegacyConfigIfNeeded(prefs)
        val storedUrl = securityManager.getProtectedString(SECURE_KEY_SERVER_URL).orEmpty()
        val url = normalizeServerUrl(storedUrl)
        val user = securityManager.getProtectedString(SECURE_KEY_USERNAME).orEmpty()
        val pass = securityManager.getProtectedString(SECURE_KEY_PASSWORD).orEmpty()
        enableEncryption = prefs.getBoolean(KEY_ENABLE_ENCRYPTION, false)
        encryptionPassword = securityManager.getProtectedString(SECURE_KEY_ENCRYPTION_PASSWORD).orEmpty()
        backupSubfolderEnabled = prefs.getBoolean(KEY_BACKUP_SUBFOLDER_ENABLED, true)
        backupSubfolderName = prefs.getString(KEY_BACKUP_SUBFOLDER_NAME, null)
            .orEmpty()
            .trim()
            .takeIf(takagi.ru.monica.webdav.WebDavUrlBuilder::isValidBackupFolderName)
            ?: takagi.ru.monica.webdav.WebDavUrlBuilder.DEFAULT_BACKUP_FOLDER

        if (url.isNotEmpty()) {
            serverUrl = url
            username = user.trim()
            password = pass
            sardine = createSardineClient()
            android.util.Log.d("WebDavHelper", "Loaded WebDAV config: encryption=$enableEncryption")
            if (url != storedUrl) {
                saveConfig()
            }
        }
    }
    
    /**
     * 
     */
    fun isConfigured(): Boolean {
        return serverUrl.isNotEmpty()
    }
    
    /**
     * 
     */
    data class WebDavConfig(
        val serverUrl: String,
        val username: String,
        val useSubfolder: Boolean = true,
        val subfolderName: String = takagi.ru.monica.webdav.WebDavUrlBuilder.DEFAULT_BACKUP_FOLDER,
    )

    /**
     * 「改动后自动同步」配置。
     *
     * @param quietMinutes 最后一次改动之后需要保持无改动的分钟数，之后才上传。
     * @param minIntervalMinutes 两次改动触发的上传之间的最小间隔；0 表示不限制。
     */
    data class ChangeTriggeredBackupConfig(
        val enabled: Boolean = false,
        val quietMinutes: Int = DEFAULT_QUIET_MINUTES,
        val minIntervalMinutes: Int = DEFAULT_MIN_INTERVAL_MINUTES
    )
    
    fun getCurrentConfig(): WebDavConfig? {
        return if (isConfigured()) {
            WebDavConfig(serverUrl, username, backupSubfolderEnabled, backupSubfolderName)
        } else {
            null
        }
    }

    /**
     * 
     * 
     */
    fun getCurrentPasswordForEdit(): String {
        return if (isConfigured()) password else ""
    }
    
    /**
     * 
     */
    fun clearConfig() {
        val previousAuthority = takagi.ru.monica.webdav.WebDavUrlBuilder.authorityOf(serverUrl)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .remove(KEY_ENABLE_ENCRYPTION)
            .remove(KEY_AUTO_BACKUP_ENABLED)
            .remove(KEY_LAST_BACKUP_TIME)
            .remove(KEY_BACKUP_RETENTION_ENABLED)
            .remove(KEY_BACKUP_RETENTION_MAX_BACKUPS)
            .remove(KEY_BACKUP_INCLUDE_PASSWORDS)
            .remove(KEY_BACKUP_INCLUDE_AUTHENTICATORS)
            .remove(KEY_BACKUP_INCLUDE_DOCUMENTS)
            .remove(KEY_BACKUP_INCLUDE_BANK_CARDS)
            .remove(KEY_BACKUP_INCLUDE_PASSKEYS)
            .remove(KEY_BACKUP_INCLUDE_GENERATOR_HISTORY)
            .remove(KEY_BACKUP_INCLUDE_IMAGES)
            .remove(KEY_BACKUP_INCLUDE_NOTES)
            .remove(KEY_BACKUP_INCLUDE_TRASH)
            .remove(KEY_BACKUP_INCLUDE_TRASH_AND_HISTORY)
            .remove(KEY_BACKUP_INCLUDE_WEBDAV_CONFIG)
            .remove(KEY_BACKUP_INCLUDE_LOCAL_KEEPASS)
            .remove(KEY_BACKUP_ENCRYPTION_FORMAT)
            .remove(KEY_BACKUP_SUBFOLDER_ENABLED)
            .remove(KEY_BACKUP_SUBFOLDER_NAME)
            .remove(KEY_SERVER_URL)
            .remove(KEY_USERNAME)
            .remove(KEY_PASSWORD)
            .remove(KEY_ENCRYPTION_PASSWORD)
            .apply()
        securityManager.removeProtectedString(SECURE_KEY_SERVER_URL)
        securityManager.removeProtectedString(SECURE_KEY_USERNAME)
        securityManager.removeProtectedString(SECURE_KEY_PASSWORD)
        securityManager.removeProtectedString(SECURE_KEY_ENCRYPTION_PASSWORD)
        serverUrl = ""
        username = ""
        password = ""
        enableEncryption = false
        encryptionPassword = ""
        backupSubfolderEnabled = true
        backupSubfolderName = takagi.ru.monica.webdav.WebDavUrlBuilder.DEFAULT_BACKUP_FOLDER
        sardine = null
        if (previousAuthority.isNotBlank()) {
            takagi.ru.monica.webdav.WebDavCertificateTrustStore.remove(previousAuthority)
        }
    }
    
    /**
     * 
     * @param enable 
     * @param encPassword 
     */
    fun configureEncryption(enable: Boolean, encPassword: String = "") {
        enableEncryption = enable
        encryptionPassword = if (enable) encPassword else ""
        saveConfig()
        android.util.Log.d("WebDavHelper", "Encryption configured: enabled=$enable")
    }
    
    /**
     * 
     */
    fun isEncryptionEnabled(): Boolean = enableEncryption
    
    /**
     * 
     */
    fun hasEncryptionPassword(): Boolean = enableEncryption && encryptionPassword.isNotEmpty()
    
    /**
     * 
     * @param enable 
     */
    fun configureAutoBackup(enable: Boolean) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_AUTO_BACKUP_ENABLED, enable).apply()
        android.util.Log.d("WebDavHelper", "Auto backup configured: enabled=$enable")
    }
    
    /**
     * 
     */
    fun isAutoBackupEnabled(): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_AUTO_BACKUP_ENABLED, false)
    }
    
    /**
     * 
     */
    fun shouldAutoBackup(): Boolean {
        if (!isAutoBackupEnabled()) {
            return false
        }
        
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastBackupTime = prefs.getLong(KEY_LAST_BACKUP_TIME, 0)
        
        // 
        if (lastBackupTime == 0L) {
            android.util.Log.d("WebDavHelper", "Never backed up before, need backup")
            return true
        }
        
        val currentTime = System.currentTimeMillis()
        val calendar = java.util.Calendar.getInstance()
        
        // 
        calendar.timeInMillis = lastBackupTime
        val lastBackupDay = calendar.get(java.util.Calendar.DAY_OF_YEAR)
        val lastBackupYear = calendar.get(java.util.Calendar.YEAR)
        
        // 
        calendar.timeInMillis = currentTime
        val currentDay = calendar.get(java.util.Calendar.DAY_OF_YEAR)
        val currentYear = calendar.get(java.util.Calendar.YEAR)
        
        // 
        val hoursSinceLastBackup = (currentTime - lastBackupTime) / (1000 * 60 * 60)
        
        // 
        val isNewDay = (currentYear > lastBackupYear) || 
                      (currentYear == lastBackupYear && currentDay > lastBackupDay)
        
        android.util.Log.d("WebDavHelper", 
            "Last backup: year=$lastBackupYear, day=$lastBackupDay, " +
            "Current: year=$currentYear, day=$currentDay, " +
            "Hours since: $hoursSinceLastBackup, " +
            "Is new day: $isNewDay")
        
        // 1: 
        if (isNewDay) {
            android.util.Log.d("WebDavHelper", "New day detected, need backup")
            return true
        }
        
        // 2: 
        if (hoursSinceLastBackup >= 12) {
            android.util.Log.d("WebDavHelper", "More than 12 hours since last backup, need backup")
            return true
        }
        
        android.util.Log.d("WebDavHelper", "No backup needed")
        return false
    }
    
    /**
     * 
     */
    fun updateLastBackupTime() {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val currentTime = System.currentTimeMillis()
        prefs.edit().putLong(KEY_LAST_BACKUP_TIME, currentTime).apply()
        android.util.Log.d("WebDavHelper", "Updated last backup time: $currentTime")
    }
    
    /**
     * 
     */
    fun getLastBackupTime(): Long {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getLong(KEY_LAST_BACKUP_TIME, 0)
    }

    /**
     * 距离允许下一次改动触发上传还需等待多少分钟；0 表示现在就可以上传。
     *
     * 与 [shouldAutoBackup] 的 12 小时闸门相互独立：这里只防止持续编辑时把整包
     * 反复推上服务器，而不是把改动触发压到周期备份的节奏上。
     */
    fun minutesUntilChangeTriggeredBackupAllowed(): Int {
        val minIntervalMinutes = getChangeTriggeredBackupConfig().minIntervalMinutes
        if (minIntervalMinutes <= 0) return 0

        val lastBackupTime = getLastBackupTime()
        if (lastBackupTime <= 0L) return 0

        val elapsedMinutes = (System.currentTimeMillis() - lastBackupTime) / 60_000L
        // 设备时钟回拨会让 elapsed 变成负数；此时放行而不是把同步永久卡住。
        if (elapsedMinutes < 0) return 0

        val remaining = minIntervalMinutes - elapsedMinutes
        return if (remaining > 0) remaining.toInt() else 0
    }

    /**
     * 读取「改动后自动同步」配置。
     *
     * 默认关闭：开启后备份频率取决于用户编辑习惯，而每次都是全量上传，
     * 应由用户明确选择而不是替他决定。
     */
    fun getChangeTriggeredBackupConfig(): ChangeTriggeredBackupConfig {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return ChangeTriggeredBackupConfig(
            enabled = prefs.getBoolean(KEY_CHANGE_TRIGGERED_ENABLED, false),
            quietMinutes = prefs.getInt(KEY_CHANGE_QUIET_MINUTES, DEFAULT_QUIET_MINUTES)
                .coerceIn(QUIET_MINUTES_RANGE),
            minIntervalMinutes = prefs.getInt(
                KEY_CHANGE_MIN_INTERVAL_MINUTES,
                DEFAULT_MIN_INTERVAL_MINUTES
            ).coerceIn(MIN_INTERVAL_MINUTES_RANGE)
        )
    }

    fun setChangeTriggeredBackupConfig(config: ChangeTriggeredBackupConfig) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean(KEY_CHANGE_TRIGGERED_ENABLED, config.enabled)
            .putInt(KEY_CHANGE_QUIET_MINUTES, config.quietMinutes.coerceIn(QUIET_MINUTES_RANGE))
            .putInt(
                KEY_CHANGE_MIN_INTERVAL_MINUTES,
                config.minIntervalMinutes.coerceIn(MIN_INTERVAL_MINUTES_RANGE)
            )
            .apply()
    }

    fun getBackupRetentionConfig(): BackupRetentionConfig {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return BackupRetentionConfig(
            enabled = prefs.getBoolean(KEY_BACKUP_RETENTION_ENABLED, false),
            maxBackups = prefs.getInt(
                KEY_BACKUP_RETENTION_MAX_BACKUPS,
                BackupRetentionConfig.DEFAULT_MAX_BACKUPS
            ).coerceIn(BackupRetentionConfig.MAX_BACKUPS_RANGE)
        )
    }

    fun setBackupRetentionConfig(config: BackupRetentionConfig) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_BACKUP_RETENTION_ENABLED, config.enabled)
            .putInt(
                KEY_BACKUP_RETENTION_MAX_BACKUPS,
                config.maxBackups.coerceIn(BackupRetentionConfig.MAX_BACKUPS_RANGE)
            )
            .apply()
    }

    /**
     * 
     */
    fun saveBackupPreferences(preferences: BackupPreferences) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().apply {
            putBoolean(KEY_BACKUP_INCLUDE_PASSWORDS, preferences.includePasswords)
            putBoolean(KEY_BACKUP_INCLUDE_AUTHENTICATORS, preferences.includeAuthenticators)
            putBoolean(KEY_BACKUP_INCLUDE_DOCUMENTS, preferences.includeDocuments)
            putBoolean(KEY_BACKUP_INCLUDE_BANK_CARDS, preferences.includeBankCards)
            putBoolean(KEY_BACKUP_INCLUDE_PASSKEYS, preferences.includePasskeys)
            putBoolean(KEY_BACKUP_INCLUDE_GENERATOR_HISTORY, preferences.includeGeneratorHistory)
            putBoolean(KEY_BACKUP_INCLUDE_IMAGES, preferences.includeImages)
            putBoolean(KEY_BACKUP_INCLUDE_NOTES, preferences.includeNotes)
            putBoolean(KEY_BACKUP_INCLUDE_TRASH, preferences.includeTrash)
            putBoolean(KEY_BACKUP_INCLUDE_TRASH_AND_HISTORY, preferences.includeTrashAndHistory)
            putBoolean(KEY_BACKUP_INCLUDE_WEBDAV_CONFIG, preferences.includeWebDavConfig)
            putBoolean(KEY_BACKUP_INCLUDE_LOCAL_KEEPASS, preferences.includeLocalKeePass)
            putString(KEY_BACKUP_ENCRYPTION_FORMAT, preferences.encryptionFormat.name)
            apply()
        }
        android.util.Log.d("WebDavHelper", "Saved backup preferences: $preferences")
    }
    
    /**
     * 
     * 
     */
    fun getBackupPreferences(): BackupPreferences {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return BackupPreferences(
            includePasswords = prefs.getBoolean(KEY_BACKUP_INCLUDE_PASSWORDS, true),
            includeAuthenticators = prefs.getBoolean(KEY_BACKUP_INCLUDE_AUTHENTICATORS, true),
            includeDocuments = prefs.getBoolean(KEY_BACKUP_INCLUDE_DOCUMENTS, true),
            includeBankCards = prefs.getBoolean(KEY_BACKUP_INCLUDE_BANK_CARDS, true),
            includePasskeys = prefs.getBoolean(KEY_BACKUP_INCLUDE_PASSKEYS, true),
            includeGeneratorHistory = prefs.getBoolean(KEY_BACKUP_INCLUDE_GENERATOR_HISTORY, true),
            includeImages = prefs.getBoolean(KEY_BACKUP_INCLUDE_IMAGES, true),
            includeNotes = prefs.getBoolean(KEY_BACKUP_INCLUDE_NOTES, true),
            includeTrash = prefs.getBoolean(KEY_BACKUP_INCLUDE_TRASH, true),
            includeTrashAndHistory = prefs.getBoolean(KEY_BACKUP_INCLUDE_TRASH_AND_HISTORY, true),
            includeWebDavConfig = prefs.getBoolean(KEY_BACKUP_INCLUDE_WEBDAV_CONFIG, false),
            includeLocalKeePass = prefs.getBoolean(KEY_BACKUP_INCLUDE_LOCAL_KEEPASS, false),
            encryptionFormat = BackupEncryptionFormat.valueOf(prefs.getString(KEY_BACKUP_ENCRYPTION_FORMAT,
                BackupEncryptionFormat.COMPATIBLE_V1.name) ?: BackupEncryptionFormat.COMPATIBLE_V1.name)
        )
    }
    
    /**
     * 
     */
    internal suspend fun testAndConfigure(
        url: String, user: String, pass: String, useSubfolder: Boolean, folderName: String,
    ): Result<Unit> {
        // Probe a separate client. Failed or cancelled edits must never become the backup target.
        val resolved = probeConnection(normalizeServerUrl(url), user.trim(), pass)
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
        return resolved.mapCatching { configure(it, user, pass, useSubfolder, folderName) }
    }

    private suspend fun probeConnection(serverUrl: String, user: String, pass: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val client = createSardineClient(serverUrl, user, pass)

            checkNetworkAndTimeSync(context)

            val candidateUrls = buildConnectionCandidates(serverUrl)
            val normalizedServer = takagi.ru.monica.webdav.WebDavUrlBuilder.normalizeServer(serverUrl)

            var resolvedUrl: String? = null
            var lastClassified: takagi.ru.monica.webdav.WebDavErrorClassifier.ClassifiedError? = null
            var lastCandidateTried: String = normalizedServer

            withTimeout(20_000L) {
                for (candidateUrl in candidateUrls) {
                    ensureActive()
                    lastCandidateTried = candidateUrl
                    try {
                        // 单次 PROPFIND（sardine.list 默认 Depth: 1）即可确认可达性与鉴权。
                        client.list(candidateUrl)
                        resolvedUrl = candidateUrl
                        break
                    } catch (e: Exception) {
                        val classified = takagi.ru.monica.webdav.WebDavErrorClassifier.classify(e)
                        android.util.Log.w("WebDavHelper", "Directory probe failed: ${classified.kind}")
                        lastClassified = classified
                        // 终止条件：被速率限制、鉴权失败、方法不被支持时立即 fail-fast
                        if (classified.kind == takagi.ru.monica.webdav.WebDavErrorKind.CertificateUntrusted ||
                            classified.kind == takagi.ru.monica.webdav.WebDavErrorKind.RateLimited ||
                            classified.kind == takagi.ru.monica.webdav.WebDavErrorKind.AuthFailed ||
                            classified.kind == takagi.ru.monica.webdav.WebDavErrorKind.MethodNotAllowed
                        ) {
                            break
                        }
                        // 其他分类则继续尝试下一个候选
                    }
                }
            }

            val resolved = resolvedUrl
            if (resolved == null) {
                val message = buildConnectionErrorMessage(lastClassified, lastCandidateTried, user)
                return@withContext Result.failure(Exception(message, lastClassified?.cause))
            }
            return@withContext Result.success(resolved)
        } catch (e: Exception) {
            ensureActive()
            android.util.Log.e("WebDavHelper", "Connection test FAILED", e)
            val classified = takagi.ru.monica.webdav.WebDavErrorClassifier.classify(e)
            val message = buildConnectionErrorMessage(
                classified,
                takagi.ru.monica.webdav.WebDavUrlBuilder.normalizeServer(serverUrl),
                user
            )
            Result.failure(Exception(message, e))
        }
    }

    private fun buildConnectionErrorMessage(
        classified: takagi.ru.monica.webdav.WebDavErrorClassifier.ClassifiedError?,
        normalizedUrl: String,
        user: String,
    ): String {
        val urlHint = if (normalizedUrl.isNotEmpty()) " ($normalizedUrl)" else ""
        val kind = classified?.kind ?: takagi.ru.monica.webdav.WebDavErrorKind.Unknown
        return when (kind) {
            takagi.ru.monica.webdav.WebDavErrorKind.CertificateUntrusted ->
                strings.get(R.string.backup_webdav_certificate_untrusted) + urlHint
            takagi.ru.monica.webdav.WebDavErrorKind.RateLimited -> {
                val wait = classified?.retryAfterMillis ?: takagi.ru.monica.webdav.WebDavBackoffState.suggestedWaitMillis(
                    takagi.ru.monica.webdav.WebDavGateway.retryScope(normalizedUrl, user)
                )
                if (wait > 0) context.getString(R.string.webdav_error_rate_limited, (wait - 1) / 1000 + 1) + urlHint
                else context.getString(R.string.bitwarden_message_server_unavailable) + urlHint
            }
            takagi.ru.monica.webdav.WebDavErrorKind.AuthFailed ->
                context.getString(R.string.webdav_error_auth_failed) + urlHint
            takagi.ru.monica.webdav.WebDavErrorKind.PermissionDenied ->
                context.getString(R.string.webdav_connection_failed,
                    classified?.cause?.message ?: context.getString(R.string.import_data_unknown_error)) + urlHint
            takagi.ru.monica.webdav.WebDavErrorKind.MethodNotAllowed ->
                context.getString(R.string.webdav_error_method_not_allowed) + urlHint
            takagi.ru.monica.webdav.WebDavErrorKind.NetworkUnreachable,
            takagi.ru.monica.webdav.WebDavErrorKind.Timeout ->
                context.getString(R.string.webdav_error_network_unreachable) + urlHint
            takagi.ru.monica.webdav.WebDavErrorKind.MalformedResponse ->
                context.getString(R.string.webdav_error_malformed_response) + urlHint
            takagi.ru.monica.webdav.WebDavErrorKind.NotFound -> strings.get(R.string.backup_webdav_not_found) + urlHint
            takagi.ru.monica.webdav.WebDavErrorKind.Ok,
            takagi.ru.monica.webdav.WebDavErrorKind.Unknown -> {
                val raw = classified?.cause?.message ?: strings.get(R.string.import_data_unknown_error)
                strings.get(R.string.webdav_connection_failed, raw) + urlHint
            }
        }
    }

    private fun portablePasswordForBackup(
        entry: PasswordEntry,
        securityManager: SecurityManager
    ): PasswordEntry {
        return entry.copy(
            password = portableSensitiveBackupValue(
                value = entry.password,
                recordType = R.string.nav_passwords,
                field = R.string.password,
                securityManager = securityManager,
                entryTitle = entry.title
            ),
            authenticatorKey = portableSensitiveBackupValue(
                value = entry.authenticatorKey,
                recordType = R.string.nav_passwords,
                field = R.string.totp_secret,
                securityManager = securityManager,
                entryTitle = entry.title
            ),
            creditCardNumber = portableSensitiveBackupValue(
                value = entry.creditCardNumber,
                recordType = R.string.nav_passwords,
                field = R.string.credit_card_number,
                securityManager = securityManager,
                entryTitle = entry.title
            ),
            creditCardCVV = portableSensitiveBackupValue(
                value = entry.creditCardCVV,
                recordType = R.string.nav_passwords,
                field = R.string.cvv,
                securityManager = securityManager,
                entryTitle = entry.title
            )
        )
    }

    private fun portableSecureItemForBackup(
        item: SecureItem,
        securityManager: SecurityManager
    ): SecureItem {
        if (
            item.itemType != ItemType.TOTP &&
            item.itemType != ItemType.BANK_CARD &&
            item.itemType != ItemType.DOCUMENT &&
            item.itemType != ItemType.BILLING_ADDRESS &&
            item.itemType != ItemType.PAYMENT_ACCOUNT
        ) return item
        val portableItemData = if (item.itemType == ItemType.TOTP) {
            PortableTotpBackupCodec.encode(
                storedItemData = item.itemData,
                entryTitle = item.title,
                decryptIfNeeded = securityManager::decryptDataIfMonicaCiphertext
            )
        } else {
            portableSensitiveBackupValue(
                value = item.itemData,
                recordType = when (item.itemType) {
                    ItemType.DOCUMENT -> R.string.nav_documents
                    ItemType.BILLING_ADDRESS -> R.string.billing_address
                    ItemType.PAYMENT_ACCOUNT -> R.string.payment_account
                    else -> R.string.nav_bank_cards
                },
                securityManager = securityManager,
                entryTitle = item.title
            )
        }
        return item.copy(itemData = portableItemData)
    }

    private fun portableSensitiveBackupValue(
        value: String,
        securityManager: SecurityManager,
        entryTitle: String,
        recordType: Int,
        field: Int? = null,
    ): String {
        if (value.isBlank()) return value
        return PortableSecretExportPolicy.resolve(
            storedValue = value,
            entryTitle = entryTitle,
            recordType = recordType,
            field = field,
            decryptIfNeeded = securityManager::decryptDataIfMonicaCiphertext,
        )
    }

    /**
     * 创建备份文件 (通用方法，用于 WebDAV 上传和本地导出)
     * @param passwords 所有密码条目
     * @param secureItems 所有其他安全数据项
     * @param preferences 备份偏好设置
     * @param allowBackupEncryption 是否允许启用备份加密
     * @param backupEncryptionPassword 本次备份显式指定的密码；为空时沿用远程备份加密配置
     * @return Result<Pair<File, BackupReport>> 包含生成的ZIP文件和备份报告
     */
    suspend fun createBackupZip(
        
        passwords: List<PasswordEntry>,
        secureItems: List<SecureItem>,
        preferences: BackupPreferences = getBackupPreferences(),
        contentScope: BackupContentScope = BackupContentScope.MONICA_LOCAL_ONLY,
        allowBackupEncryption: Boolean = true,
        backupEncryptionPassword: String? = null,
        skippedPasskeys: List<FailedItem> = emptyList(),
        selectedPortableArchive: Boolean = false,
        restrictToSelection: Boolean = selectedPortableArchive,
    ): Result<Pair<File, BackupReport>> = BackupTemporaryFiles.deliverOnIo(
        discard = { result -> result.getOrNull()?.first?.delete() },
    ) {
        var temporary: BackupTemporaryFiles.Workspace? = null
        var backupArtifact: File? = null
        var completed = false
        try {
            // 验证：检查是否至少启用了一种内容类型
            if (!preferences.hasAnyEnabled()) {
                android.util.Log.w("WebDavHelper", "Backup cancelled: no content types selected")
                return@deliverOnIo Result.failure(Exception(strings.get(R.string.backup_select_content)))
            }

            android.util.Log.d(
                "WebDavHelper",
                "Creating backup zip: scope=$contentScope, preferences=$preferences, " +
                    "inputPasswords=${passwords.size}, inputSecureItems=${secureItems.size}"
            )

            // P0修复：错误跟踪
            val failedItems = mutableListOf<FailedItem>()
            val warnings = mutableListOf<String>()
            var dataComplete = true
            fun incompleteWarning(message: String) {
                dataComplete = false
                warnings.add(message)
            }
            var connectionCredentialsSkipped = false
            var successPasswordCount = 0
            var successNoteCount = 0
            var successImageCount = 0
            var successSteamMaFileCount = 0
            var totalPasskeyCount = 0
            var successPasskeyCount = 0
            var mdbxFallbackItemCount = 0
            val securityManager = SecurityManager(context)
            val steamMaFileBackups = if (preferences.includeAuthenticators) {
                runCatching { createSteamMaFileBackups(securityManager) }
                    .onFailure { error ->
                        android.util.Log.w("WebDavHelper", "Failed to prepare Steam maFile backups: ${error.javaClass.simpleName}")
                        incompleteWarning(strings.get(R.string.backup_report_backup_failed, "Steam maFile", error.message ?: strings.get(R.string.import_data_unknown_error)))
                    }
                    .getOrDefault(emptyList())
            } else {
                emptyList()
            }

            // 1. 创建临时导出文件/目录
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val backupEncryptPassword = BackupEncryptionPolicy.resolvePassword(
                allowBackupEncryption = allowBackupEncryption,
                explicitPassword = backupEncryptionPassword,
                configuredEncryptionEnabled = enableEncryption,
                configuredEncryptionPassword = encryptionPassword,
            )
            val shouldEncryptBackup = backupEncryptPassword != null
            require(!selectedPortableArchive || (shouldEncryptBackup && restrictToSelection))
            require(!restrictToSelection || !preferences.includeWebDavConfig)
            require(skippedPasskeys.isEmpty() || shouldEncryptBackup) { context.getString(R.string.passkey_partial_requires_encryption) }
            val workspace = BackupTemporaryFiles.create(context.cacheDir).also { temporary = it }
            val cacheBackupDir = workspace.directory
            val passwordsCsvFile = workspace.file("Monica_${timestamp}_password.csv")
            val foldersRootDir = File(cacheBackupDir, "folders")
            val passwordHistoryJsonFile = workspace.file("password_history.json")
            val historyJsonFile = workspace.file("Monica_${timestamp}_generated_history.json")
            val zipFile = workspace.file("monica_backup_$timestamp.zip")
            // The caller owns the completed artifact; cleanup only owns its intermediates.
            val finalFile = File.createTempFile("monica_backup_${timestamp}_",
                if (shouldEncryptBackup) ".enc.zip" else ".zip", context.cacheDir)
                .also { backupArtifact = it }

                // 2. 根据偏好设置过滤密码数据
                val backupPasswordCandidates = if (preferences.includePasswords) passwords else emptyList()
                val includedMdbxPasswordCount = backupPasswordCandidates.count { entry ->
                    entry.isMdbxEntry() &&
                        BackupContentPolicy.shouldIncludePassword(entry, contentScope)
                }
                val filteredPasswords = backupPasswordCandidates
                    .filter { BackupContentPolicy.shouldIncludePassword(it, contentScope) }
                    .map(BackupContentPolicy::sanitizePasswordForMonicaBackup)
                    .map { portablePasswordForBackup(it, securityManager) }
                mdbxFallbackItemCount += includedMdbxPasswordCount
                val skippedExternalPasswordCount = backupPasswordCandidates.size - filteredPasswords.size
                val repairedDetachedPasswordCount =
                    backupPasswordCandidates.count(BackupContentPolicy::isLikelyDetachedKeePassPassword)
                if (skippedExternalPasswordCount > 0) {
                    warnings.add(strings.get(R.string.backup_external_passwords_skipped, skippedExternalPasswordCount))
                }
                if (repairedDetachedPasswordCount > 0) {
                    warnings.add(strings.get(R.string.backup_detached_passwords_repaired, repairedDetachedPasswordCount))
                }
                android.util.Log.d(
                    "WebDavHelper",
                    "Backup password selection: scope=$contentScope, candidates=${backupPasswordCandidates.size}, " +
                        "included=${filteredPasswords.size}, skipped=$skippedExternalPasswordCount"
                )
                
                // 3. 根据偏好设置过滤安全项目
                val backupSecureItemCandidates = secureItems.filter { item ->
                    when (item.itemType) {
                        ItemType.TOTP -> preferences.includeAuthenticators
                        ItemType.DOCUMENT -> preferences.includeDocuments
                        ItemType.BANK_CARD -> preferences.includeBankCards
                        ItemType.BILLING_ADDRESS -> preferences.includeBankCards || preferences.includeDocuments
                        ItemType.PAYMENT_ACCOUNT -> preferences.includeBankCards || preferences.includeDocuments
                        ItemType.NOTE -> preferences.includeNotes
                        else -> true
                    }
                }
                val includedMdbxSecureItemCount = backupSecureItemCandidates.count { item ->
                    item.isMdbxOwned() &&
                        BackupContentPolicy.shouldIncludeSecureItem(item, contentScope)
                }
                val filteredSecureItems = backupSecureItemCandidates
                    .filter { BackupContentPolicy.shouldIncludeSecureItem(it, contentScope) }
                    .map(BackupContentPolicy::sanitizeSecureItemForMonicaBackup)
                    .map { portableSecureItemForBackup(it, securityManager) }
                mdbxFallbackItemCount += includedMdbxSecureItemCount
                val skippedExternalSecureItemCount =
                    backupSecureItemCandidates.size - filteredSecureItems.size
                val repairedDetachedSecureItemCount =
                    backupSecureItemCandidates.count(BackupContentPolicy::isLikelyDetachedKeePassSecureItem)
                if (skippedExternalSecureItemCount > 0) {
                    warnings.add(strings.get(R.string.backup_external_items_skipped, skippedExternalSecureItemCount))
                }
                if (repairedDetachedSecureItemCount > 0) {
                    warnings.add(strings.get(R.string.backup_detached_items_repaired, repairedDetachedSecureItemCount))
                }
                android.util.Log.d(
                    "WebDavHelper",
                    "Backup secure item selection: scope=$contentScope, candidates=${backupSecureItemCandidates.size}, " +
                        "included=${filteredSecureItems.size}, skipped=$skippedExternalSecureItemCount"
                )

                // 分类过滤后的项目
                val totpItems = filteredSecureItems.filter { it.itemType == ItemType.TOTP }
                val cardWalletItems = filteredSecureItems.filter {
                    it.itemType == ItemType.BANK_CARD ||
                        it.itemType == ItemType.DOCUMENT ||
                        it.itemType == ItemType.BILLING_ADDRESS ||
                        it.itemType == ItemType.PAYMENT_ACCOUNT
                }
                val noteItems = filteredSecureItems.filter { it.itemType == ItemType.NOTE }

                val database = takagi.ru.monica.data.PasswordDatabase.getDatabase(context)
                val categoryDao = database.categoryDao()
                val customFieldDao = database.customFieldDao()
                val passwordHistoryDao = database.passwordHistoryDao()
                val passkeyDao = database.passkeyDao()
                val passkeyCandidates = if (preferences.includePasskeys) {
                    passkeyDao.getAllPasskeysSync()
                } else {
                    emptyList()
                }
                val scopedPasskeys = passkeyCandidates.filter { BackupContentPolicy.shouldIncludePasskey(it, contentScope) }
                // Recheck every key on retry. A repaired key belongs in the archive and a new
                // failure must be presented for confirmation, even if a row ID was reused.
                val approved = skippedPasskeys.toSet()
                val omittedPasskeys = mutableListOf<FailedItem>()
                fun recordPasskeyFailure(item: FailedItem) {
                    if (item in approved) omittedPasskeys.add(item) else failedItems.add(item)
                }
                val passkeysForBackup = scopedPasskeys
                totalPasskeyCount = passkeysForBackup.size
                mdbxFallbackItemCount += passkeysForBackup.count { it.isMdbxOwned() }
                val skippedExternalPasskeyCount = passkeyCandidates.size - scopedPasskeys.size
                if (skippedExternalPasskeyCount > 0) {
                    warnings.add(strings.get(R.string.backup_external_passkeys_skipped, skippedExternalPasskeyCount))
                }
                android.util.Log.d(
                    "WebDavHelper",
                    "Backup passkey selection: scope=$contentScope, candidates=${passkeyCandidates.size}, " +
                        "included=${passkeysForBackup.size}, skipped=$skippedExternalPasskeyCount"
                )
                if (passkeysForBackup.isNotEmpty() && !shouldEncryptBackup) {
                    throw PasskeyBackupEncryptionRequiredException(
                        context.getString(
                            R.string.passkey_backup_encryption_required,
                            passkeysForBackup.size,
                        )
                    )
                }
                val allCategories = try { categoryDao.getAllCategories().first() } catch (e: Exception) {
                        incompleteWarning(strings.get(R.string.backup_report_backup_failed, "Categories", e.message ?: strings.get(R.string.import_data_unknown_error)))
                        emptyList()
                    }
                val categoryMap = allCategories.associateBy { it.id }
                val passwordCategoryById = filteredPasswords.associate { it.id to it.categoryId }
                val iconNames = linkedSetOf<String>()
                val imageNames = linkedSetOf<String>()
                fun collectIcon(type: String?, value: String?) {
                    if (!type.equals("UPLOADED", ignoreCase = true) || value.isNullOrBlank()) return
                    if (value == "null" || value.startsWith("device-asset:") || value.startsWith("mdbx:")) return
                    iconNames.add(File(value).name)
                }
                fun collectAuthenticatorIcon(payload: String) {
                    if (!payload.trimStart().startsWith('{')) return
                    val fields = Json.parseToJsonElement(payload).jsonObject
                    collectIcon(fields["customIconType"]?.jsonPrimitive?.contentOrNull,
                        fields["customIconValue"]?.jsonPrimitive?.contentOrNull)
                }
                fun collectImages(item: SecureItem) {
                    if (!preferences.includeImages || item.imagePaths.isBlank()) return
                    try {
                        Json.parseToJsonElement(item.imagePaths).jsonArray.forEach { element ->
                            val name = element.jsonPrimitive.content
                            if (name.isBlank() || name.startsWith("device-asset:")) return@forEach
                            if (name.endsWith(".enc")) imageNames.add(name)
                            else incompleteWarning(strings.get(R.string.backup_report_file_missing, strings.get(R.string.backup_content_images)))
                        }
                    } catch (error: IllegalArgumentException) {
                        incompleteWarning(strings.get(R.string.backup_report_parse_failed, strings.get(R.string.backup_content_images)))
                    }
                }
                filteredSecureItems.forEach(::collectImages)

                // 4. 导出密码数据到JSON
                if (preferences.includePasswords && filteredPasswords.isNotEmpty()) {
                    val json = Json { prettyPrint = false }
                    
                    // 收集所有自定义字段用于CSV导出
                    val allCustomFieldsMap = mutableMapOf<Long, List<CustomFieldBackupEntry>>()
                    val driveFields = if (selectedPortableArchive) {
                        takagi.ru.monica.repository.CustomFieldRepository(customFieldDao)
                            .getFieldsByEntryIds(filteredPasswords.map { it.id })
                    } else null
                    
                    filteredPasswords.forEach { password ->
                        try {
                            val categoryName = password.categoryId?.let { id -> categoryMap[id]?.name }
                            
                            // 获取自定义字段
                            val fields = try {
                                val rows = if (driveFields == null) customFieldDao.getFieldsByEntryIdSync(password.id)
                                    else driveFields[password.id].orEmpty().sortedWith(compareBy({ it.sortOrder }, { it.id }))
                                rows.map { field ->
                                    CustomFieldBackupEntry(
                                        title = field.title,
                                        value = field.value,
                                        isProtected = field.isProtected
                                    )
                                }
                            } catch (e: Exception) {
                                incompleteWarning(strings.get(R.string.backup_report_serialize_failed, e.message ?: strings.get(R.string.import_data_unknown_error)))
                                emptyList()
                            }
                            
                            // 保存到映射中供CSV导出使用
                            if (fields.isNotEmpty()) {
                                allCustomFieldsMap[password.id] = fields
                            }
                            
                            val backup = PasswordBackupEntry(
                                id = password.id,
                                title = password.title,
                                username = password.username,
                                password = password.password,
                                website = password.website,
                                notes = password.notes,
                                isFavorite = password.isFavorite,
                                sortOrder = password.sortOrder,
                                categoryId = password.categoryId,
                                categoryName = categoryName,
                                appPackageName = password.appPackageName,
                                appName = password.appName,
                                email = password.email,
                                phone = password.phone,
                                boundNoteId = password.boundNoteId,
                                addressLine = password.addressLine, city = password.city, state = password.state,
                                zipCode = password.zipCode, country = password.country,
                                creditCardNumber = password.creditCardNumber, creditCardHolder = password.creditCardHolder,
                                creditCardExpiry = password.creditCardExpiry, creditCardCVV = password.creditCardCVV,
                                isArchived = password.isArchived, archivedAt = password.archivedAt?.time,
                                keepassDatabaseId = null,
                                keepassGroupPath = null,
                                bitwardenVaultId = null,
                                bitwardenFolderId = null,
                                createdAt = password.createdAt.time,
                                updatedAt = password.updatedAt.time,
                                authenticatorKey = password.authenticatorKey,  // ✅ 直接备份验证器密钥
                                passkeyBindings = password.passkeyBindings,
                                sshKeyData = password.sshKeyData,
                                passwordGroupId = password.explicitPasswordGroupId(),
                                // ✅ 第三方登录(SSO)字段
                                loginType = password.loginType,
                                ssoProvider = password.ssoProvider,
                                ssoRefEntryId = password.ssoRefEntryId,
                                customIconType = password.customIconType,
                                customIconValue = normalizeBackupIconValue(password.customIconType, password.customIconValue),
                                customIconUpdatedAt = password.customIconUpdatedAt,
                                // ✅ WIFI 扩展元数据
                                wifiMetadata = password.wifiMetadata,
                                // ✅ 自定义字段
                                customFields = fields
                            )
                            collectIcon(password.customIconType, password.customIconValue)
                            val folderKey = toFolderKey(categoryName)
                            val targetDir = File(foldersRootDir, "$folderKey/passwords")
                            if (!targetDir.exists()) targetDir.mkdirs()
                            val fileName = "password_${password.id}_${password.createdAt.time}.json"
                            val target = File(targetDir, fileName)
                            target.writeText(json.encodeToString(PasswordBackupEntry.serializer(), backup), Charsets.UTF_8)
                            successPasswordCount++
                        } catch (e: Exception) {
                            android.util.Log.e("WebDavHelper", "Password export failed: ${e.javaClass.simpleName}")
                            failedItems.add(FailedItem(
                                id = password.id,
                                type = strings.get(R.string.item_type_password),
                                title = password.title,
                                reason = strings.get(R.string.backup_report_serialize_failed, e.message ?: strings.get(R.string.import_data_unknown_error))
                            ))
                        }
                    }
                    
                    try {
                        exportPasswordsToCSV(filteredPasswords, passwordsCsvFile, allCustomFieldsMap)
                    } catch (e: Exception) {
                        passwordsCsvFile.delete()
                        android.util.Log.w("WebDavHelper", "CSV backup failed: ${e.javaClass.simpleName}")
                    }

                    try {
                        val historyByEntryId = passwordHistoryDao.getAllHistorySync()
                            .groupBy(PasswordHistoryEntry::entryId)
                        val passwordHistoryBackups = filteredPasswords.flatMap { password ->
                            historyByEntryId[password.id].orEmpty().mapNotNull { historyEntry ->
                                normalizePasswordHistoryForBackup(historyEntry, securityManager)
                            }
                        }
                        if (passwordHistoryBackups.isNotEmpty()) {
                            passwordHistoryJsonFile.writeText(
                                Json.encodeToString(
                                    kotlinx.serialization.builtins.ListSerializer(PasswordHistoryBackupEntry.serializer()),
                                    passwordHistoryBackups
                                ),
                                Charsets.UTF_8
                            )
                        }
                    } catch (e: Exception) {
                        android.util.Log.w("WebDavHelper", "Password history backup failed: ${e.javaClass.simpleName}")
                        incompleteWarning(strings.get(R.string.backup_report_backup_failed, strings.get(R.string.password_history_title), e.message ?: strings.get(R.string.import_data_unknown_error)))
                    }

                    try {
                        if (allCategories.isNotEmpty()) {
                            val categoriesFile = File(cacheBackupDir, "categories.json")
                            val categoryBackups = allCategories.map { cat ->
                                CategoryBackupEntry(cat.id, cat.name, cat.sortOrder)
                            }
                            categoriesFile.writeText(
                                Json.encodeToString(kotlinx.serialization.builtins.ListSerializer(CategoryBackupEntry.serializer()), categoryBackups),
                                Charsets.UTF_8
                            )
                        }
                    } catch (e: Exception) {
                        android.util.Log.w("WebDavHelper", "Category backup failed: ${e.javaClass.simpleName}")
                            incompleteWarning(strings.get(R.string.backup_report_backup_failed, strings.get(R.string.backup_component_settings), e.message ?: strings.get(R.string.import_data_unknown_error)))
                    }
                }

                // 5. 导出 TOTP（新格式：folders/<category>/authenticators/*.json）
                if (totpItems.isNotEmpty()) {
                    val json = Json { prettyPrint = false }
                    totpItems.forEach { item ->
                        try {
                            val categoryName = item.categoryId?.let { id -> categoryMap[id]?.name }
                            collectAuthenticatorIcon(item.itemData)
                            val backup = TotpBackupEntry(
                                id = item.id,
                                title = item.title,
                                itemData = normalizeRestoredTotpItemData(item.itemData, item.title),
                                notes = item.notes,
                                isFavorite = item.isFavorite,
                                isArchived = item.isArchived,
                                archivedAt = item.archivedAt?.time,
                                sortOrder = item.sortOrder,
                                imagePaths = item.imagePaths,
                                keepassDatabaseId = null,
                                keepassGroupPath = null,
                                bitwardenVaultId = null,
                                bitwardenFolderId = null,
                                createdAt = item.createdAt.time,
                                updatedAt = item.updatedAt.time,
                                categoryName = categoryName
                            )
                            val folderKey = toFolderKey(categoryName)
                            val targetDir = File(foldersRootDir, "$folderKey/authenticators")
                            if (!targetDir.exists()) targetDir.mkdirs()
                            val fileName = "totp_${item.id}_${item.createdAt.time}.json"
                            val target = File(targetDir, fileName)
                            target.writeText(json.encodeToString(TotpBackupEntry.serializer(), backup), Charsets.UTF_8)
                        } catch (e: Exception) {
                            failedItems.add(
                                FailedItem(
                                    id = item.id,
                                    type = strings.get(R.string.item_type_authenticator),
                                    title = item.title,
                                    reason = strings.get(R.string.backup_report_serialize_failed, e.message ?: strings.get(R.string.import_data_unknown_error))
                                )
                            )
                        }
                    }
                }

                // 6. 导出卡包资料（新格式：folders/<category>/{bank_cards|documents|billing_addresses|payment_accounts}/*.json）
                if (cardWalletItems.isNotEmpty()) {
                    val json = Json { prettyPrint = false }
                    cardWalletItems.forEach { item ->
                        try {
                            val categoryName = item.categoryId?.let { id -> categoryMap[id]?.name }
                            val backup = CardWalletBackupEntry(
                                id = item.id,
                                itemType = item.itemType.name,
                                title = item.title,
                                itemData = item.itemData,
                                notes = item.notes,
                                isFavorite = item.isFavorite,
                                isArchived = item.isArchived,
                                archivedAt = item.archivedAt?.time,
                                sortOrder = item.sortOrder,
                                imagePaths = item.imagePaths,
                                keepassDatabaseId = null,
                                keepassGroupPath = null,
                                bitwardenVaultId = null,
                                bitwardenFolderId = null,
                                createdAt = item.createdAt.time,
                                updatedAt = item.updatedAt.time,
                                categoryName = categoryName
                            )
                            val folderKey = toFolderKey(categoryName)
                            val targetDir = when (item.itemType) {
                                ItemType.BANK_CARD -> File(foldersRootDir, "$folderKey/bank_cards")
                                ItemType.DOCUMENT -> File(foldersRootDir, "$folderKey/documents")
                                ItemType.BILLING_ADDRESS -> File(foldersRootDir, "$folderKey/billing_addresses")
                                ItemType.PAYMENT_ACCOUNT -> File(foldersRootDir, "$folderKey/payment_accounts")
                                else -> null
                            } ?: return@forEach
                            if (!targetDir.exists()) targetDir.mkdirs()
                            val filePrefix = when (item.itemType) {
                                ItemType.BANK_CARD -> "bank_card"
                                ItemType.DOCUMENT -> "document"
                                ItemType.BILLING_ADDRESS -> "billing_address"
                                ItemType.PAYMENT_ACCOUNT -> "payment_account"
                                else -> "secure_item"
                            }
                            val fileName = "${filePrefix}_${item.id}_${item.createdAt.time}.json"
                            val target = File(targetDir, fileName)
                            target.writeText(
                                json.encodeToString(CardWalletBackupEntry.serializer(), backup),
                                Charsets.UTF_8
                            )
                        } catch (e: Exception) {
                            failedItems.add(
                                FailedItem(
                                    id = item.id,
                                    type = when (item.itemType) {
                                        ItemType.BANK_CARD -> strings.get(R.string.item_type_bank_card)
                                        ItemType.DOCUMENT -> strings.get(R.string.item_type_document)
                                        ItemType.BILLING_ADDRESS -> strings.get(R.string.billing_address)
                                        ItemType.PAYMENT_ACCOUNT -> strings.get(R.string.payment_account)
                                        else -> strings.get(R.string.backup_component_secure_items)
                                    },
                                    title = item.title,
                                    reason = strings.get(R.string.backup_report_serialize_failed, e.message ?: strings.get(R.string.import_data_unknown_error))
                                )
                            )
                        }
                    }
                }

                // 6.5 导出笔记
                if (noteItems.isNotEmpty()) {
                    val json = Json { prettyPrint = false }
                    val uniqueNames = allCategories.groupingBy { it.name }.eachCount()
                    val folderUuids = mutableMapOf<Long, String?>()
                    val localNotes = backupSecureItemCandidates.filter { it.itemType == ItemType.NOTE && it.isLocalOnlyItem() }
                        .mapTo(mutableSetOf()) { it.id }
                    noteItems.forEach { item ->
                        try {
                            val categoryName = item.categoryId?.let { id -> categoryMap[id]?.name }
                            val folder = item.categoryId?.let(categoryMap::get)
                            val folderUuid = if (folder != null && item.id in localNotes && folder.name.isNotBlank() &&
                                folder.isMonicaLocalCategory() && !folder.isBitwardenLinkedCategory() && uniqueNames[folder.name] == 1
                            ) folderUuids.getOrPut(folder.id) {
                                if (categoryDao.hasExternalEntries(folder.id)) null
                                else DeviceRoomVaultMetadata.folderIdentity(database, folder.id)
                            } else null
                            val backup = NoteBackupEntry(
                                id = item.id,
                                title = item.title,
                                notes = item.notes,
                                itemData = item.itemData,
                                isFavorite = item.isFavorite,
                                isArchived = item.isArchived,
                                archivedAt = item.archivedAt?.time,
                                sortOrder = item.sortOrder,
                                imagePaths = item.imagePaths,
                                keepassDatabaseId = null,
                                keepassGroupPath = null,
                                bitwardenVaultId = null,
                                bitwardenFolderId = null,
                                createdAt = item.createdAt.time,
                                updatedAt = item.updatedAt.time,
                                localFolderUuid = folderUuid,
                                categoryName = categoryName
                            )
                            val folderKey = toFolderKey(categoryName)
                            val targetDir = File(foldersRootDir, "$folderKey/notes")
                            if (!targetDir.exists()) targetDir.mkdirs()
                            val fileName = "note_${item.id}_${item.createdAt.time}.json"
                            val target = File(targetDir, fileName)
                            target.writeText(json.encodeToString(NoteBackupEntry.serializer(), backup), Charsets.UTF_8)
                            successNoteCount++
                        } catch (e: Exception) {
                            failedItems.add(FailedItem(
                                id = item.id,
                                type = strings.get(R.string.nav_notes),
                                title = item.title,
                                reason = strings.get(R.string.backup_report_serialize_failed, e.message ?: strings.get(R.string.import_data_unknown_error))
                            ))
                        }
                    }
                }

                // 7. 创建 ZIP
                // 6.8 导出 Passkeys
                if (passkeysForBackup.isNotEmpty()) {
                    try {
                        val json = Json { prettyPrint = false }
                        passkeysForBackup.forEach { passkey ->
                                val keyAttempt = runCatching { PasskeyBackupPortabilityPolicy.prepareExport(
                                    encryptedBackup = shouldEncryptBackup,
                                    storedPrivateKey = passkey.privateKeyAlias,
                                    resolvePrivateKey = { stored ->
                                        PasskeyPrivateKeyStore.resolve(securityManager, stored)
                                    },
                                    normalizePrivateKey = PasskeyPrivateKeySupport::exportPkcs8Base64,
                                    exportLegacyAlias = PasskeyPrivateKeySupport::normalizeForBitwardenUpload,
                                ) }
                                keyAttempt.exceptionOrNull()?.let { if (it is kotlinx.coroutines.CancellationException) throw it }
                                if (keyAttempt.isFailure) {
                                    recordPasskeyFailure(FailedItem(passkey.id, context.getString(R.string.backup_content_passkeys),
                                        passkey.displayTitle(), context.getString(R.string.backup_passkey_unreadable), passkey.credentialId))
                                    return@forEach
                                }
                                val keyDecision = keyAttempt.getOrThrow()
                                val portablePrivateKey = when (keyDecision) {
                                    is PasskeyBackupPortabilityPolicy.ExportDecision.Ready -> {
                                        keyDecision.privateKeyMaterial
                                    }
                                    PasskeyBackupPortabilityPolicy.ExportDecision.EncryptionRequired -> {
                                        throw PasskeyBackupEncryptionRequiredException(
                                            context.getString(
                                                R.string.passkey_backup_encryption_required,
                                                passkeysForBackup.size,
                                            )
                                        )
                                    }
                                    PasskeyBackupPortabilityPolicy.ExportDecision.PrivateKeyMissing -> {
                                        recordPasskeyFailure(
                                            FailedItem(
                                                id = passkey.id,
                                                passkeyCredentialId = passkey.credentialId,
                                                type = context.getString(R.string.backup_content_passkeys),
                                                title = passkey.displayTitle(),
                                                reason = context.getString(
                                                    if (PasskeyPrivateKeyStore.hasUsablePrivateKey(securityManager, passkey.privateKeyAlias))
                                                        R.string.backup_passkey_device_bound
                                                    else R.string.backup_passkey_unavailable
                                                ),
                                            )
                                        )
                                        return@forEach
                                    }
                                }
                                val derivedCategoryId = passkey.categoryId
                                    ?: passkey.boundPasswordId?.let { passwordCategoryById[it] }
                                val categoryName = derivedCategoryId?.let { id -> categoryMap[id]?.name }
                                val backup = PasskeyBackupEntry(
                                    credentialId = passkey.credentialId,
                                    rpId = passkey.rpId,
                                    rpName = passkey.rpName,
                                    userId = passkey.userId,
                                    userName = passkey.userName,
                                    userDisplayName = passkey.userDisplayName,
                                    publicKeyAlgorithm = passkey.publicKeyAlgorithm,
                                    publicKey = passkey.publicKey,
                                    privateKeyAlias = portablePrivateKey,
                                    createdAt = passkey.createdAt,
                                    lastUsedAt = passkey.lastUsedAt,
                                    useCount = passkey.useCount,
                                    iconUrl = passkey.iconUrl,
                                    isDiscoverable = passkey.isDiscoverable,
                                    isUserVerificationRequired = passkey.isUserVerificationRequired,
                                    transports = passkey.transports,
                                    aaguid = passkey.aaguid,
                                    signCount = passkey.signCount,
                                    backupEligible = passkey.backupEligible,
                                    backupState = passkey.backupState,
                                    notes = passkey.notes,
                                    boundPasswordId = passkey.boundPasswordId,
                                    passkeyMode = normalizePasskeyMode(passkey.passkeyMode),
                                    categoryName = categoryName
                                )
                                val folderKey = toFolderKey(categoryName)
                                val targetDir = File(foldersRootDir, "$folderKey/passkeys")
                                if (!targetDir.exists()) targetDir.mkdirs()
                                val safeId = passkey.credentialId.replace("/", "_")
                                val fileName = "passkey_${safeId}.json"
                                val target = File(targetDir, fileName)
                                target.writeText(json.encodeToString(PasskeyBackupEntry.serializer(), backup), Charsets.UTF_8)
                                successPasskeyCount++
                        }
                    } catch (e: PasskeyBackupEncryptionRequiredException) {
                        throw e
                    } catch (e: Exception) {
                        android.util.Log.w("WebDavHelper", "Failed to backup passkeys: ${e.javaClass.simpleName}")
                        throw e
                    }
                }

                if (mdbxFallbackItemCount > 0) {
                    warnings.add(
                        strings.get(R.string.backup_mdbx_local_restore, mdbxFallbackItemCount)
                    )
                }

                val localKeePassDatabasesForBackup = if (preferences.includeLocalKeePass) {
                    runCatching {
                        takagi.ru.monica.data.PasswordDatabase.getDatabase(context)
                            .localKeePassDatabaseDao()
                            .getAllDatabasesSync()
                    }
                } else {
                    null
                }
                val databaseWithInternalKeyFile = localKeePassDatabasesForBackup
                    ?.getOrNull()
                    ?.firstOrNull { !it.keyFileInternalPath.isNullOrBlank() }
                if (KeePassBackupEntryPolicy.requiresEncryptedBackup(
                        hasInternalKeyFileCopy = databaseWithInternalKeyFile != null,
                        backupEncrypted = shouldEncryptBackup,
                    )
                ) {
                    throw KeePassKeyFileBackupEncryptionRequiredException(
                        strings.get(R.string.backup_keepass_enable_encryption, databaseWithInternalKeyFile?.name.orEmpty())
                    )
                }

                val passwordOwners = hashSetOf<Long>()
                val itemOwners = hashSetOf<Long>()
                if (restrictToSelection) {
                    filteredPasswords.mapTo(passwordOwners) { it.id }
                    filteredSecureItems.mapTo(itemOwners) { it.id }
                }
                ZipOutputStream(FileOutputStream(zipFile).buffered(64 * 1024)).use { zipOut ->
                    if (omittedPasskeys.isNotEmpty()) {
                        val omitted = org.json.JSONArray()
                        omittedPasskeys.forEach { item -> omitted.put(org.json.JSONObject()
                            .put("id", item.id).put("type", "passkey").put("title", item.title).put("reason", item.reason)) }
                        val manifest = org.json.JSONObject().put("schemaVersion", 1).put("complete", false).put("skippedItems", omitted)
                        addBytesToZip(zipOut, manifest.toString().toByteArray(Charsets.UTF_8), "monica_partial_backup.json")
                    }
                    if (preferences.includePasswords && filteredPasswords.isNotEmpty()) {
                        val manifest = org.json.JSONObject().put("schemaVersion", 1)
                            .put("passwordCount", filteredPasswords.size)
                        addBytesToZip(zipOut, manifest.toString().toByteArray(), "monica_passwords.json")
                    }
                    if (foldersRootDir.exists()) {
                        addDirectoryToZip(zipOut, foldersRootDir, "folders")
                    }
                    if (steamMaFileBackups.isNotEmpty()) {
                        val steamMaFilesDir = File(cacheBackupDir, "steam_mafiles")
                        if (!steamMaFilesDir.exists()) steamMaFilesDir.mkdirs()
                        steamMaFileBackups.forEach { backup ->
                            try {
                                val maFile = File(steamMaFilesDir, backup.fileName)
                                maFile.writeText(backup.content, Charsets.UTF_8)
                                addFileToZip(zipOut, maFile, "$STEAM_MAFILE_BACKUP_DIR/${backup.fileName}")
                                successSteamMaFileCount++
                            } catch (e: Exception) {
                                failedItems.add(
                                    FailedItem(
                                        id = 0,
                                        type = STEAM_MAFILE_BACKUP_TYPE,
                                        title = backup.fileName,
                                        reason = strings.get(R.string.backup_report_write_failed, e.message ?: strings.get(R.string.import_data_unknown_error))
                                    )
                                )
                            }
                        }
                    }
                    if (preferences.includePasswords && passwordsCsvFile.exists()) {
                        addFileToZip(zipOut, passwordsCsvFile, passwordsCsvFile.name)
                    }
                    if (preferences.includePasswords && passwordHistoryJsonFile.exists()) {
                        addFileToZip(zipOut, passwordHistoryJsonFile, passwordHistoryJsonFile.name)
                    }
                    if (preferences.includeGeneratorHistory || (restrictToSelection && preferences.shouldIncludeGeneratorHistory())) {
                        try {
                            val historyManager = PasswordHistoryManager(context)
                            val historyJson = historyManager.exportHistoryJson()
                            historyJsonFile.writeText(historyJson, Charsets.UTF_8)
                            addFileToZip(zipOut, historyJsonFile, historyJsonFile.name)
                        } catch (e: Exception) {
                            android.util.Log.w("WebDavHelper", "Failed to export history: ${e.javaClass.simpleName}")
                            incompleteWarning(strings.get(R.string.backup_report_backup_failed, strings.get(R.string.password_history_title), e.message ?: strings.get(R.string.import_data_unknown_error)))
                        }
                    }
                    // 7.6 备份回收站数据
                    if (preferences.includeTrash || (restrictToSelection && preferences.shouldIncludeTrash())) {
                        try {
                            val database = takagi.ru.monica.data.PasswordDatabase.getDatabase(context)
                            val passwordEntryDao = database.passwordEntryDao()
                            val secureItemDao = database.secureItemDao()
                            
                            // 获取已删除的密码
                            val deletedPasswords = passwordEntryDao.getDeletedEntriesSync().filter {
                                !restrictToSelection || it.isLocalOnlyEntry()
                            }
                            // 获取已删除的安全项目
                            val deletedSecureItems = secureItemDao.getDeletedItemsSync().filter {
                                !restrictToSelection || it.isLocalOnlyItem()
                            }
                            if (restrictToSelection) {
                                deletedPasswords.mapTo(passwordOwners) { it.id }
                                deletedSecureItems.mapTo(itemOwners) { it.id }
                            }
                            
                            val json = Json { prettyPrint = false }
                            val trashDir = File(cacheBackupDir, "trash")
                            if (!trashDir.exists()) trashDir.mkdirs()
                            
                            // 备份已删除的密码
                            if (deletedPasswords.isNotEmpty()) {
                                val categoryDao = database.categoryDao()
                                val allCategories = try { categoryDao.getAllCategories().first() } catch (e: Exception) {
                        incompleteWarning(strings.get(R.string.backup_report_backup_failed, "Categories", e.message ?: strings.get(R.string.import_data_unknown_error)))
                        emptyList()
                    }
                                val categoryMap = allCategories.associateBy { it.id }
                                
                                val trashPasswordBackups = deletedPasswords.map { deletedPassword ->
                                    val password = portablePasswordForBackup(deletedPassword, securityManager)
                                    collectIcon(password.customIconType, password.customIconValue)
                                    val categoryName = password.categoryId?.let { id -> categoryMap[id]?.name }
                                    TrashPasswordBackupEntry(
                                        id = password.id,
                                        title = password.title,
                                        username = password.username,
                                        password = password.password,
                                        website = password.website,
                                        notes = password.notes,
                                        isFavorite = password.isFavorite,
                                        categoryId = password.categoryId,
                                        categoryName = categoryName,
                                        email = password.email,
                                        phone = password.phone,
                                        sortOrder = password.sortOrder, appPackageName = password.appPackageName,
                                        appName = password.appName, boundNoteId = password.boundNoteId,
                                        addressLine = password.addressLine, city = password.city, state = password.state,
                                        zipCode = password.zipCode, country = password.country,
                                        creditCardNumber = password.creditCardNumber, creditCardHolder = password.creditCardHolder,
                                        creditCardExpiry = password.creditCardExpiry, creditCardCVV = password.creditCardCVV,
                                        isArchived = password.isArchived, archivedAt = password.archivedAt?.time,
                                        wifiMetadata = password.wifiMetadata,
                                        createdAt = password.createdAt.time,
                                        updatedAt = password.updatedAt.time,
                                        authenticatorKey = password.authenticatorKey,
                                        passkeyBindings = password.passkeyBindings,
                                        sshKeyData = password.sshKeyData,
                                        passwordGroupId = password.explicitPasswordGroupId(),
                                        deletedAt = password.deletedAt?.time,
                                        // ✅ 第三方登录(SSO)字段
                                        loginType = password.loginType,
                                        ssoProvider = password.ssoProvider,
                                        ssoRefEntryId = password.ssoRefEntryId,
                                        customIconType = password.customIconType,
                                        customIconValue = password.customIconValue,
                                        customIconUpdatedAt = password.customIconUpdatedAt
                                    )
                                }
                                val trashPasswordsFile = File(trashDir, "trash_passwords.json")
                                trashPasswordsFile.writeText(
                                    json.encodeToString(
                                        kotlinx.serialization.builtins.ListSerializer(TrashPasswordBackupEntry.serializer()),
                                        trashPasswordBackups
                                    ),
                                    Charsets.UTF_8
                                )
                                addFileToZip(zipOut, trashPasswordsFile, "trash/${trashPasswordsFile.name}")
                            }
                            
                            // 备份已删除的安全项目
                            if (deletedSecureItems.isNotEmpty()) {
                                val trashSecureItemBackups = deletedSecureItems.map { deletedItem ->
                                    val item = portableSecureItemForBackup(deletedItem, securityManager)
                                    collectImages(item)
                                    val normalizedItemData = if (item.itemType == ItemType.TOTP) {
                                        collectAuthenticatorIcon(item.itemData)
                                        normalizeRestoredTotpItemData(item.itemData, item.title)
                                    } else {
                                        item.itemData
                                    }
                                    TrashSecureItemBackupEntry(
                                        id = item.id,
                                        title = item.title,
                                        itemType = item.itemType.name,
                                        itemData = normalizedItemData,
                                        notes = item.notes,
                                        isFavorite = item.isFavorite,
                                        isArchived = item.isArchived,
                                        archivedAt = item.archivedAt?.time,
                                        imagePaths = item.imagePaths,
                                        createdAt = item.createdAt.time,
                                        updatedAt = item.updatedAt.time,
                                        deletedAt = item.deletedAt?.time,
                                        categoryId = item.categoryId
                                    )
                                }
                                val trashSecureItemsFile = File(trashDir, "trash_secure_items.json")
                                trashSecureItemsFile.writeText(
                                    json.encodeToString(
                                        kotlinx.serialization.builtins.ListSerializer(TrashSecureItemBackupEntry.serializer()),
                                        trashSecureItemBackups
                                    ),
                                    Charsets.UTF_8
                                )
                                addFileToZip(zipOut, trashSecureItemsFile, "trash/${trashSecureItemsFile.name}")
                            }
                            
                            trashDir.deleteRecursively()
                            val totalTrashCount = deletedPasswords.size + deletedSecureItems.size
                            android.util.Log.d("WebDavHelper", "Backup $totalTrashCount trash items (${deletedPasswords.size} passwords, ${deletedSecureItems.size} secure items)")
                        } catch (e: Exception) {
                            if (e is kotlinx.coroutines.CancellationException || e is PortableSecretExportException) throw e
                            android.util.Log.w("WebDavHelper", "Failed to backup trash: ${e.javaClass.simpleName}")
                            incompleteWarning(strings.get(R.string.backup_report_backup_failed, strings.get(R.string.backup_content_trash), e.message ?: strings.get(R.string.import_data_unknown_error)))
                        }
                    }
                    
                    // Write each referenced file once, including shared live/trash assets.
                    fun writeAsset(directory: String, name: String, prefix: String): Boolean {
                        val dir = File(context.filesDir, directory)
                        val file = File(dir, name)
                        if (name.isBlank() || name.contains("..") || name.contains('\\') || File(name).name != name ||
                            !file.isFile || file.canonicalFile.parentFile != dir.canonicalFile || file.length() == 0L
                        ) {
                            incompleteWarning(strings.get(R.string.backup_report_file_missing, File(name).name))
                            return false
                        }
                        addFileToZip(zipOut, file, "$prefix/$name")
                        return true
                    }
                    imageNames.forEach { if (writeAsset("secure_images", it, "images")) successImageCount++ }
                    iconNames.forEach { writeAsset("password_icons", it, "password_icons") }

                    // A selective Drive export must not silently include account templates or recovery settings.
                    // Select all disables the Passkey switch when the vault has no local Passkeys.
                    if (!restrictToSelection || preferences.allEnabled() ||
                        (preferences.copy(includePasskeys = true).allEnabled() && passkeyDao.getLocalPasskeyCount() == 0)) {
                        val configWarningCount = warnings.size
                        writeCommonAccountBackup(zipOut, cacheBackupDir, warnings)
                        writePortableAppSettingsBackup(
                            zipOut = zipOut,
                            cacheBackupDir = cacheBackupDir,
                            backupEncryptPassword = backupEncryptPassword,
                            warnings = warnings,
                        )
                        if (warnings.size != configWarningCount) dataComplete = false
                    }
                    if (preferences.includeWebDavConfig && isConfigured()) {
                        connectionCredentialsSkipped = writeConnectionConfigBackup(
                            zipOut = zipOut,
                            cacheBackupDir = cacheBackupDir,
                            backupEncryptPassword = backupEncryptPassword,
                            warnings = warnings,
                        )
                    }
                    
                    // KeePass WebDAV 已下线，不再备份 keepass_webdav_config.json。
                    
                    // 7.9 ✅ 备份本地 KeePass 数据库
                    if (preferences.includeLocalKeePass) {
                        try {
                            val allKeePassDatabases = localKeePassDatabasesForBackup
                                ?.getOrThrow()
                                .orEmpty()

                            if (allKeePassDatabases.isNotEmpty()) {
                                val keepassDir = File(cacheBackupDir, "keepass")
                                if (!keepassDir.exists()) keepassDir.mkdirs()
                                
                                val json = Json { prettyPrint = false }
                                val keyFileStore = KeePassKeyFileStore(context)
                                var backupCount = 0
                                
                                allKeePassDatabases.forEach { kpDb: takagi.ru.monica.data.LocalKeePassDatabase ->
                                    try {
                                        val keyFileBytes = try {
                                            kpDb.keyFileInternalPath
                                                ?.takeIf { it.isNotBlank() }
                                                ?.let(keyFileStore::readInternal)
                                        } catch (e: Exception) {
                                            throw KeePassKeyFileBackupUnavailableException(
                                                strings.get(R.string.backup_keepass_key_read_failed, kpDb.name, e.message ?: strings.get(R.string.import_data_unknown_error)),
                                                e,
                                            )
                                        }
                                        val keyFileFingerprint = keyFileBytes?.let(KeePassKeyFileStore::fingerprint)
                                        if (
                                            keyFileBytes != null &&
                                            !kpDb.keyFileFingerprint.isNullOrBlank() &&
                                            !keyFileFingerprint.equals(kpDb.keyFileFingerprint, ignoreCase = true)
                                        ) {
                                            throw KeePassKeyFileBackupUnavailableException(
                                                strings.get(R.string.backup_keepass_key_fingerprint_failed, kpDb.name)
                                            )
                                        }
                                        val keyFileEntryName = keyFileBytes?.let {
                                            "keepass/keepass_${kpDb.id}.key"
                                        }
                                        // 备份数据库元信息
                                        val metaBackup = KeePassDatabaseBackupEntry(
                                            id = kpDb.id,
                                            name = kpDb.name,
                                            description = kpDb.description ?: "",
                                            originalStorageLocation = kpDb.storageLocation.name,
                                            originalFilePath = kpDb.filePath,
                                            isDefault = kpDb.isDefault,
                                            lastSyncTime = kpDb.lastSyncedAt,
                                            createdAt = kpDb.createdAt,
                                            updatedAt = kpDb.lastAccessedAt,
                                            keyFileName = kpDb.keyFileName,
                                            keyFileFingerprint = keyFileFingerprint,
                                            keyFileEntryName = keyFileEntryName,
                                        )
                                        
                                        // 备份数据库文件内容
                                        val fileContent: ByteArray? = when (kpDb.storageLocation) {
                                            takagi.ru.monica.data.KeePassStorageLocation.INTERNAL -> {
                                                val dbFile = File(context.filesDir, kpDb.filePath)
                                                dbFile.takeIf { it.exists() }?.readBytes()
                                            }
                                            takagi.ru.monica.data.KeePassStorageLocation.EXTERNAL -> {
                                                try {
                                                    val uri = android.net.Uri.parse(kpDb.filePath)
                                                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                                                } catch (e: Exception) {
                                                    android.util.Log.w("WebDavHelper", "Failed to read external KeePass file: ${e.javaClass.simpleName}")
                                                    null
                                                }
                                            }
                                        }
                                        
                                        if (fileContent != null) {
                                            // 写入元信息
                                            val metaFile = File(keepassDir, "keepass_${kpDb.id}_meta.json")
                                            metaFile.writeText(json.encodeToString(KeePassDatabaseBackupEntry.serializer(), metaBackup), Charsets.UTF_8)
                                            addFileToZip(zipOut, metaFile, "keepass/${metaFile.name}")

                                            if (keyFileBytes != null && keyFileEntryName != null) {
                                                addBytesToZip(zipOut, keyFileBytes, keyFileEntryName)
                                            }
                                            
                                            // 写入数据库文件
                                            val dataFile = File(keepassDir, "keepass_${kpDb.id}.kdbx")
                                            dataFile.writeBytes(fileContent)
                                            addFileToZip(zipOut, dataFile, "keepass/${dataFile.name}")
                                            
                                            backupCount++
                                        } else {
                                            incompleteWarning(strings.get(R.string.backup_report_file_missing, kpDb.name))
                                        }
                                    } catch (e: KeePassKeyFileBackupEncryptionRequiredException) {
                                        throw e
                                    } catch (e: KeePassKeyFileBackupUnavailableException) {
                                        throw e
                                    } catch (e: Exception) {
                                        android.util.Log.w("WebDavHelper", "Failed to backup KeePass database ${kpDb.id}: ${e.javaClass.simpleName}")
                                        incompleteWarning(strings.get(R.string.backup_keepass_failed, kpDb.name))
                                    }
                                }
                                
                                keepassDir.deleteRecursively()
                                android.util.Log.d("WebDavHelper", "Backup $backupCount KeePass databases")
                            }
                        } catch (e: KeePassKeyFileBackupEncryptionRequiredException) {
                            throw e
                        } catch (e: KeePassKeyFileBackupUnavailableException) {
                            throw e
                        } catch (e: Exception) {
                            android.util.Log.w("WebDavHelper", "Failed to backup KeePass databases: ${e.javaClass.simpleName}")
                            incompleteWarning(strings.get(R.string.backup_report_backup_failed, strings.get(R.string.backup_content_local_keepass), e.message ?: strings.get(R.string.import_data_unknown_error)))
                        }
                    }

                    // 附件备份：保留旧 `attachments/` 同机恢复格式；加密备份额外写入可跨设备恢复的 portable 格式。
                    // 对应 spec Requirement 9.5。仅备份 LOCAL 附件（Bitwarden/KeePass 附件有自己的远端/kdbx 容器）。
                    try {
                        val attachmentRepository =
                            takagi.ru.monica.attachments.AttachmentContainer.repository(context)
                        val attachmentStorage = File(context.filesDir, "secure_attachments")
                        val localAttachments = attachmentRepository.listAllActiveLocalAttachments()
                            .filter { attachment ->
                                attachment.sourceEnum == takagi.ru.monica.attachments.model.AttachmentSource.LOCAL &&
                                    (!restrictToSelection || attachment.parentPasswordId in passwordOwners ||
                                        attachment.parentSecureItemId in itemOwners)
                            }

                        // Drive always encrypts the portable payload. Keep legacy blobs for other callers only.
                        if (localAttachments.isNotEmpty() && !selectedPortableArchive) {
                            // 1. 写入密文 blob（按 Room 中存的 local_path 去取）
                            val writtenBlobs = mutableSetOf<String>()
                            localAttachments.forEach { att ->
                                val blobName = att.localPath ?: return@forEach
                                if (blobName in writtenBlobs) return@forEach
                                val blobFile = File(attachmentStorage, blobName)
                                if (blobFile.isFile) {
                                    addFileToZip(zipOut, blobFile, "attachments/$blobName")
                                    writtenBlobs += blobName
                                } else {
                                    incompleteWarning(strings.get(R.string.backup_report_file_missing, blobName))
                                }
                            }

                            // 2. 写入元数据 manifest
                            val manifestJson = takagi.ru.monica.attachments.backup
                                .AttachmentBackupCodec.encode(localAttachments)
                            val metaFile = File(cacheBackupDir, "attachments_meta.json")
                            metaFile.writeText(manifestJson, Charsets.UTF_8)
                            addFileToZip(zipOut, metaFile, "attachments/attachments_meta.json")
                            metaFile.delete()

                            android.util.Log.d(
                                "WebDavHelper",
                                "Backup attachments: ${localAttachments.size} records, ${writtenBlobs.size} blobs"
                            )

                        }

                        if (localAttachments.isNotEmpty()) {
                            if (shouldEncryptBackup) {
                                val portable = takagi.ru.monica.attachments.backup.PortableAttachmentBackup
                                    .export(context, localAttachments)
                                val portableEntries = mutableListOf<takagi.ru.monica.attachments.backup.PortableAttachmentBackup.Entry>()
                                if (selectedPortableArchive) zipOut.setLevel(java.util.zip.Deflater.BEST_SPEED)
                                portable.payloads.forEach { payload ->
                                    val zipEntry = ZipEntry(payload.entryName)
                                    zipOut.putNextEntry(zipEntry)
                                    val written = takagi.ru.monica.attachments.backup.PortableAttachmentBackup
                                        .writePayload(context, payload, zipOut)
                                    zipOut.closeEntry()
                                    if (written) {
                                        portableEntries += payload.entry
                                    } else {
                                        incompleteWarning(strings.get(R.string.backup_attachment_failed, payload.attachment.fileName))
                                    }
                                }
                                if (selectedPortableArchive) zipOut.setLevel(java.util.zip.Deflater.DEFAULT_COMPRESSION)
                                val portableMetaFile = File(cacheBackupDir, "attachments_portable.json")
                                portableMetaFile.writeText(
                                    takagi.ru.monica.attachments.backup.PortableAttachmentBackup
                                        .encodeManifest(portableEntries),
                                    Charsets.UTF_8
                                )
                                addFileToZip(
                                    zipOut,
                                    portableMetaFile,
                                    takagi.ru.monica.attachments.backup.PortableAttachmentBackup.MANIFEST_ENTRY
                                )
                                portableMetaFile.delete()
                                android.util.Log.d(
                                    "WebDavHelper",
                                    "Backup portable attachments: ${portableEntries.size}/${localAttachments.size}"
                                )
                                if (portableEntries.size < localAttachments.size) {
                                    incompleteWarning(strings.get(R.string.backup_attachment_decrypt_failed, localAttachments.size - portableEntries.size))
                                }
                            } else {
                                incompleteWarning(strings.get(R.string.backup_attachment_encryption_required))
                            }
                        }
                    } catch (e: Exception) {
                        android.util.Log.w("WebDavHelper", "Failed to backup attachments: ${e.javaClass.simpleName}")
                        incompleteWarning(strings.get(R.string.backup_report_backup_failed, strings.get(R.string.attachment_section_title), e.message ?: strings.get(R.string.import_data_unknown_error)))
                    }
                }

                // 8. 加密
                if (shouldEncryptBackup) {
                    val encryptResult = EncryptionHelper.encryptFile(
                        inputFile = zipFile,
                        outputFile = finalFile,
                        password = checkNotNull(backupEncryptPassword),
                        strings = strings,
                        format = preferences.encryptionFormat,
                    )
                    if (encryptResult.isFailure) throw encryptResult.exceptionOrNull()!!
                } else {
                    zipFile.copyTo(finalFile, overwrite = true)
                }

                // 生成报告
                val totalImageCount = imageNames.size
                val totalCounts = ItemCounts(
                    passwords = backupPasswordCandidates.size,
                    notes = noteItems.size,
                    totp = totpItems.size,
                    bankCards = cardWalletItems.count { it.itemType == ItemType.BANK_CARD },
                    documents = cardWalletItems.count { it.itemType == ItemType.DOCUMENT },
                    billingAddresses = cardWalletItems.count { it.itemType == ItemType.BILLING_ADDRESS },
                    paymentAccounts = cardWalletItems.count { it.itemType == ItemType.PAYMENT_ACCOUNT },
                    passkeys = totalPasskeyCount - omittedPasskeys.size,
                    steamMaFiles = steamMaFileBackups.size,
                    images = totalImageCount
                )
                val successCounts = ItemCounts(
                    passwords = successPasswordCount,
                    notes = successNoteCount,
                    totp = totpItems.size,
                    bankCards = cardWalletItems.count { it.itemType == ItemType.BANK_CARD },
                    documents = cardWalletItems.count { it.itemType == ItemType.DOCUMENT },
                    billingAddresses = cardWalletItems.count { it.itemType == ItemType.BILLING_ADDRESS },
                    paymentAccounts = cardWalletItems.count { it.itemType == ItemType.PAYMENT_ACCOUNT },
                    passkeys = successPasskeyCount,
                    steamMaFiles = successSteamMaFileCount,
                    images = successImageCount
                )
                val report = BackupReport(
                    dataComplete = dataComplete,
                    success = failedItems.isEmpty(),
                    totalItems = totalCounts,
                    successItems = successCounts,
                    failedItems = failedItems,
                    warnings = warnings,
                    connectionCredentialsSkipped = connectionCredentialsSkipped,
                    skippedItems = omittedPasskeys
                )
                android.util.Log.d(
                    "WebDavHelper",
                    "Backup zip created: scope=$contentScope, " +
                        "passwords=${successCounts.passwords}/${totalCounts.passwords}, " +
                        "totp=${successCounts.totp}/${totalCounts.totp}, " +
                        "steamMaFiles=${successCounts.steamMaFiles}/${totalCounts.steamMaFiles}, " +
                        "notes=${successCounts.notes}/${totalCounts.notes}, warnings=${warnings.size}, failures=${failedItems.size}"
                )

                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                val result = Result.success(Pair(finalFile, report))
                completed = true
                result
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Result.failure(e)
        } finally {
            if (!completed) backupArtifact?.delete()
            try { temporary?.close() }
            catch (error: Throwable) { backupArtifact?.delete(); throw error }
        }
    }

    /**
     * 创建并上传备份
     * 使用锁机制防止并发备份导致的内存溢出
     */
    suspend fun createAndUploadBackup(
        passwords: List<PasswordEntry>,
        secureItems: List<SecureItem>,
        preferences: BackupPreferences = getBackupPreferences(),
        isPermanent: Boolean = false,
        isManualTrigger: Boolean = true,  // 默认为手动触发
        contentScope: BackupContentScope = BackupContentScope.MONICA_LOCAL_ONLY,
        skippedPasskeys: List<FailedItem> = emptyList(),
        progress: TransferProgressReporter = TransferProgressReporter.None,
    ): Result<BackupReport> = withContext(Dispatchers.IO) {
        // 检查是否已有备份正在进行
        if (!backupLock.compareAndSet(false, true)) {
            android.util.Log.w("WebDavHelper", "Backup already in progress, ignoring request")
            return@withContext Result.failure(Exception(strings.get(R.string.backup_already_running)))
        }
        
        try {
            android.util.Log.d(
                "WebDavHelper",
                "Starting backup with ${passwords.size} passwords and ${secureItems.size} secure items, scope=$contentScope"
            )
            
            // 调用重构后的创建方法
            progress.report(TransferProgress(TransferPhase.PACKING))
            val createResult = createBackupZip(
                passwords = passwords,
                secureItems = secureItems,
                preferences = preferences,
                contentScope = contentScope,
                skippedPasskeys = skippedPasskeys
            )
            
            if (createResult.isFailure) {
                return@withContext Result.failure(createResult.exceptionOrNull() ?: Exception(strings.get(R.string.webdav_create_backup_failed)))
            }

            val (backupFile, report) = createResult.getOrThrow()
            
            android.util.Log.d("WebDavHelper", "Backup file created: ${backupFile.length() / 1024}KB")

            try {
                if (!report.success || report.failedItems.isNotEmpty() || !report.dataComplete) {
                    android.util.Log.e(
                        "WebDavHelper",
                        "Backup upload blocked because generated backup is incomplete: " +
                            "failures=${report.failedItems.size}, " +
                            "passwords=${report.successItems.passwords}/${report.totalItems.passwords}, " +
                            "totp=${report.successItems.totp}/${report.totalItems.totp}, " +
                            "notes=${report.successItems.notes}/${report.totalItems.notes}, " +
                            "passkeys=${report.successItems.passkeys}/${report.totalItems.passkeys}"
                    )
                }
                report.requireCloudUpload(skippedPasskeys, strings.get(R.string.backup_incomplete_upload_blocked))

                // 上传
                val partial = report.skippedItems.isNotEmpty()
                val uploadResult = uploadBackup(backupFile, isPermanent || partial, isPartial = partial, progress = progress)
                
                if (uploadResult.isSuccess) {
                    if (!partial) updateLastBackupTime()

                    // Cleanup must not run until a complete replacement has been uploaded.
                    val cleanupResult = if (partial) Result.success(Unit)
                    else cleanupBackups(protectedBackupName = uploadResult.getOrThrow()).map { Unit }
                    cleanupResult.onFailure { error ->
                        android.util.Log.w("WebDavHelper", "Backup uploaded, but retention cleanup failed", error)
                    }

                    // A cleanup failure is a warning; the new backup is already safely uploaded.
                    val finalReport = report.copy(
                        warnings = if (cleanupResult.isFailure) {
                            report.warnings + context.getString(R.string.webdav_cleanup_failed)
                        } else {
                            report.warnings
                        }
                    )
                    Result.success(finalReport)
                } else {
                    Result.failure(uploadResult.exceptionOrNull() ?: Exception(strings.get(R.string.backup_upload_failed)))
                }
            } finally {
                // 上传完成后删除生成的 ZIP 文件
                backupFile.delete()
            }
        } catch (e: OutOfMemoryError) {
            android.util.Log.e("WebDavHelper", "Out of memory during backup", e)
            System.gc()
            Result.failure(Exception(strings.get(R.string.backup_memory_insufficient)))
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.e("WebDavHelper", "Backup failed", e)
            Result.failure(
                if (e is IncompleteBackupException) e
                else Exception(strings.get(R.string.webdav_backup_failed, e.message ?: strings.get(R.string.import_data_unknown_error)))
            )
        } finally {
            // 释放备份锁
            backupLock.set(false)
            android.util.Log.d("WebDavHelper", "Backup lock released")
        }
    }
    
    /**
     * 导出密码到CSV文件
     * @param passwords 密码条目列表
     * @param file 目标CSV文件
     * @param customFieldsMap 密码ID到自定义字段列表的映射（可选）
     */
    private fun exportPasswordsToCSV(
        passwords: List<PasswordEntry>, 
        file: File,
        customFieldsMap: Map<Long, List<CustomFieldBackupEntry>> = emptyMap()
    ) {
        file.outputStream().use { output ->
            BufferedWriter(OutputStreamWriter(output, Charsets.UTF_8)).use { writer ->
                // 写入BOM标记
                writer.write("\uFEFF")
                
                // 写入列标题（包含自定义字段列）
                writer.write("name,url,username,password,note,email,phone,custom_fields")
                writer.newLine()
                
                val json = Json { prettyPrint = false }
                
                // 写入数据行
                passwords.forEach { entry ->
                    val displayName = entry.title.ifBlank { entry.website.ifBlank { entry.username } }
                    
                    // 序列化自定义字段为JSON
                    val fields = customFieldsMap[entry.id].orEmpty()
                    val customFieldsJson = if (fields.isEmpty()) "" else json.encodeToString(
                        kotlinx.serialization.builtins.ListSerializer(CustomFieldBackupEntry.serializer()), fields
                    )

                    CsvRecords.writeRow(
                        writer, displayName, entry.website, entry.username, entry.password,
                        buildPasswordNoteWithMetadata(entry), entry.email, entry.phone, customFieldsJson
                    )
                }
            }
        }
    }

    private suspend fun createSteamMaFileBackups(
        securityManager: SecurityManager
    ): List<SteamMaFileBackupEntry> {
        val repository = SteamAccountRepository(
            SteamDatabase.getDatabase(context).steamAccountDao(),
            securityManager
        )
        return repository.getAccounts()
            .filter { it.steamId.isNotBlank() && it.sharedSecret.isNotBlank() }
            .map { account ->
                SteamMaFileBackupEntry(
                    fileName = SteamMaFileBackupCodec.fileName(account),
                    content = SteamMaFileBackupCodec.encode(account)
                )
            }
    }

    private fun isSteamMaFileBackupEntry(normalizedEntryName: String): Boolean {
        val lowerName = normalizedEntryName.lowercase(Locale.ROOT)
        return lowerName.startsWith("$STEAM_MAFILE_BACKUP_DIR/") &&
            (lowerName.endsWith(".mafile") || lowerName.endsWith(".json"))
    }

    private fun restoreSteamMaFilePayload(file: File): SteamMaFilePayload? {
        return runCatching {
            SteamMaFileParser().parse(
                maFileContent = file.readText(Charsets.UTF_8),
                fileName = file.name
            )
        }.onFailure { error ->
            android.util.Log.w("WebDavHelper", "Failed to parse Steam maFile: ${error.javaClass.simpleName}")
        }.getOrNull()
    }
    
    /**
     * 异常：需要密码
     */
    class PasswordRequiredException(message: String) : Exception(message)

    /**
     * 异常：备份中包含 Monica 配置，需由上层明确是否覆盖本地配置
     */
    class MonicaConfigDecisionRequiredException(
        val configEntries: List<String>,
        message: String
    ) : Exception(message)

    private fun normalizeBackupEntryName(entryName: String): String {
        return entryName.replace('\\', '/').trimStart('/').lowercase(Locale.ROOT)
    }

    private fun isMonicaConfigEntry(normalizedEntryName: String, rawEntryName: String): Boolean {
        if (normalizedEntryName.startsWith("monica_config/")) {
            return true
        }
        val rawName = rawEntryName.substringAfterLast('/').lowercase(Locale.ROOT)
        return rawName == "webdav_config.json" ||
            rawName == "bitwarden_vaults.json" ||
            rawName == "keepass_webdav_config.json"
    }

    private fun detectMonicaConfigEntries(zipFile: File): List<String> {
        val entries = linkedSetOf<String>()
        ZipInputStream(FileInputStream(zipFile)).use { zipIn ->
            var entry = zipIn.nextEntry
            while (entry != null) {
                val normalizedEntryName = normalizeBackupEntryName(entry.name)
                if (isMonicaConfigEntry(normalizedEntryName, entry.name)) {
                    entries += normalizedEntryName
                }
                zipIn.closeEntry()
                entry = zipIn.nextEntry
            }
        }
        return entries.toList()
    }

    /**
     * 从备份文件恢复数据 (通用方法，用于 WebDAV 下载后恢复和本地导入)
     * @param backupFile 本地备份文件（ZIP）
     * @param decryptPassword 解密密码 (如果文件已加密)
     * @return Result<RestoreResult> 包含恢复的数据和报告
     */
    suspend fun restoreFromBackupFile(
        backupFile: File,
        decryptPassword: String? = null,
        overwrite: Boolean = false,
        restoreMonicaConfig: Boolean? = true,
        importDataOnly: Boolean = false,
        progress: TransferProgressReporter = TransferProgressReporter.None,
    ): Result<RestoreResult> = BackupTemporaryFiles.deliverOnIo(
        discard = { result -> result.getOrNull()?.content?.portableAttachments?.close() },
    ) {
        val state = RestoreReadState()
        try {
            val workspace = BackupTemporaryFiles.create(context.cacheDir).also { state.temporary = it }
            readRestoreBackupFile(backupFile, decryptPassword, overwrite, restoreMonicaConfig, importDataOnly,
                progress, workspace, state)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Result.failure(Exception(strings.get(R.string.webdav_restore_failed,
                e.message ?: strings.get(R.string.import_data_unknown_error)), e))
        } finally {
            state.decryptedBackup?.delete()
            if (!state.handedOff) state.stagedAttachmentFiles.forEach { it.delete() }
            if (state.handedOff) state.temporary?.close() else state.temporary?.discard()
        }
    }


    /** Per-call ownership; cleanup stays outside the large parsing coroutine. */
    private class RestoreReadState {
        val stagedAttachmentFiles = mutableSetOf<File>()
        var decryptedBackup: File? = null
        var handedOff = false
        var temporary: BackupTemporaryFiles.Workspace? = null
    }

    private class RestoreReadCounters {
        // P0修复：错误跟踪
        val failedItems = mutableListOf<FailedItem>()
        val warnings = mutableListOf<String>()
        var backupPasswordCount = 0
        var backupNoteCount = 0
        var backupTotpCount = 0
        var backupCardCount = 0
        var backupDocCount = 0
        var backupBillingAddressCount = 0
        var backupPaymentAccountCount = 0
        var backupImageCount = 0
        var backupPasskeyCount = 0
        var backupSteamMaFileCount = 0
        var restoredPasswordCount = 0
        var restoredNoteCount = 0
        var restoredCardCount = 0
        var restoredDocCount = 0
        var restoredBillingAddressCount = 0
        var restoredPaymentAccountCount = 0
        var restoredImageCount = 0
        var restoredPasskeyCount = 0
        var missingPasskeyPrivateKeyCount = 0
        var restoredSteamMaFileCount = 0
        var detectedMonicaConfigEntries = emptyList<String>()
        val csvFailures = mutableMapOf<ItemType, Int>()

        fun recordCsvFailure(type: ItemType?, source: String, reason: String) {
            failedItems += FailedItem(0, "CSV", source, reason)
            if (type != null) csvFailures[type] = csvFailures.getOrDefault(type, 0) + 1
        }

    }

    private class RestoreParsedEntries {
        val pendingCustomFields = mutableMapOf<Long, List<CustomFieldBackupEntry>>()
        val passwordPaths = mutableSetOf<String>()
        var passwordManifestSeen = false
        val passwordIds = mutableSetOf<Long>()
        var expectedPasswordCount: Int? = null
        var duplicatePasswordCsv = false

        val passwordsWithMetadata = mutableListOf<Pair<PasswordEntry, String?>>()  // ✅ 存储密码和分类名称
        val notesWithMetadata = mutableListOf<Pair<DataExportImportManager.ExportItem, String?>>()
        val noteFolders = mutableMapOf<String, MutableSet<String?>>()
        val totpWithMetadata = mutableListOf<Pair<DataExportImportManager.ExportItem, String?>>()
        val bankCardsWithMetadata = mutableListOf<Pair<DataExportImportManager.ExportItem, String?>>()
        val documentsWithMetadata = mutableListOf<Pair<DataExportImportManager.ExportItem, String?>>()
        val billingAddressesWithMetadata = mutableListOf<Pair<DataExportImportManager.ExportItem, String?>>()
        val paymentAccountsWithMetadata = mutableListOf<Pair<DataExportImportManager.ExportItem, String?>>()
        val passkeysWithMetadata = mutableListOf<Pair<PasskeyEntry, String?>>()
        val passwords = mutableListOf<PasswordEntry>()
        val secureItems = mutableListOf<DataExportImportManager.ExportItem>()
        val passkeys = mutableListOf<PasskeyEntry>()
        val steamMaFiles = mutableListOf<SteamMaFilePayload>()
        val passwordHistory = mutableListOf<PasswordHistoryBackupEntry>()
        val nativeTokens = mutableListOf<takagi.ru.monica.transfer.NativeTokenBackup>()
        var nativeTokenFileCount = 0
        // Keep each write tied to the extracted file owned by this restore's temporary workspace.
        val pendingWrites = linkedMapOf<File, suspend () -> Unit>()
        val pendingKeePassMetadata = mutableMapOf<Long, KeePassDatabaseBackupEntry>()
        val pendingKeePassKeyFiles = mutableMapOf<Long, ByteArray>()
        val pendingKeePassDatabases = mutableMapOf<Long, File>()
        val invalidKeePassRestoreIds = mutableSetOf<Long>()
        val pendingAttachments = mutableListOf<takagi.ru.monica.attachments.backup.AttachmentBackupCodec.Entry>()
        val pendingPortableAttachmentEntries =
            mutableListOf<takagi.ru.monica.attachments.backup.PortableAttachmentBackup.Entry>()
        val pendingPortableAttachmentPayloads = mutableMapOf<String, File>()

        // 临时存储CSV文件路径，延后处理
        var passwordsCsvFile: File? = null
        val secureCsvFiles = linkedMapOf<File, String>()

    }

    private fun readLegacySecureItems(
        entries: RestoreParsedEntries,
        counters: RestoreReadCounters,
    ): List<DataExportImportManager.ExportItem> {
        // Validate every legacy source, including types also supplied by JSON, before any writes.
        val legacySecureItems = mutableListOf<DataExportImportManager.ExportItem>()
        val jsonBackedTypes = buildSet {
            if (entries.notesWithMetadata.isNotEmpty()) add(ItemType.NOTE)
            if (entries.totpWithMetadata.isNotEmpty()) add(ItemType.TOTP)
            if (entries.bankCardsWithMetadata.isNotEmpty()) add(ItemType.BANK_CARD)
            if (entries.documentsWithMetadata.isNotEmpty()) add(ItemType.DOCUMENT)
        }
        for ((csvFile, entryName) in entries.secureCsvFiles) {
            val role = when {
                entryName.endsWith("_notes.csv", true) -> LegacyMonicaSecureCsvRole.NOTES_ONLY
                entryName.endsWith("_totp.csv", true) -> LegacyMonicaSecureCsvRole.TOTP_ONLY
                entryName.endsWith("_cards_docs.csv", true) -> LegacyMonicaSecureCsvRole.CARDS_DOCS_ONLY
                else -> LegacyMonicaSecureCsvRole.GENERIC_SECURE
            }
            try {
                val parsed = LegacyMonicaZipCsvRestoreParser.parseSecureItems(csvFile, role, strings, entryName)
                for (failure in parsed.failures) {
                    counters.recordCsvFailure(failure.type, "$entryName #${failure.record}", failure.reason)
                }
                for (item in parsed.items) {
                    val type = ItemType.valueOf(item.itemType)
                    if (type in jsonBackedTypes) continue
                    try {
                        legacySecureItems += sanitizeSecureExportItemForMonicaRestore(
                            normalizeRestoredTotpItem(item), entryName
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        counters.recordCsvFailure(type, entryName, strings.get(R.string.backup_report_parse_failed, "CSV"))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                counters.recordCsvFailure(null, entryName, strings.get(R.string.backup_report_parse_failed, "CSV"))
            } finally {
                csvFile.delete()
            }
        }
        return legacySecureItems
    }

    private suspend fun readRestoreBackupFile(
        backupFile: File,
        decryptPassword: String?,
        overwrite: Boolean,
        restoreMonicaConfig: Boolean?,
        importDataOnly: Boolean,
        progress: TransferProgressReporter,
        workspace: BackupTemporaryFiles.Workspace,
        state: RestoreReadState,
    ): Result<RestoreResult> {
        val counters = RestoreReadCounters()
        return with(counters) {
            // 1. 检测是否加密
            val isEncrypted = EncryptionHelper.isEncryptedFile(backupFile)
            val resolvedDecryptPassword = if (isEncrypted) {
                (decryptPassword ?: if (importDataOnly) null else encryptionPassword)?.takeIf { it.isNotEmpty() }
            } else {
                decryptPassword
            }

            // 2. 解密文件 (如果需要)
            val zipFile = if (isEncrypted) {
                val password = resolvedDecryptPassword
                if (password == null) {
                    return Result.failure(PasswordRequiredException(strings.get(R.string.backup_password_required)))
                }

                val decryptedFile = workspace.file("restore_decrypted_${System.nanoTime()}.zip")
                    .also { state.decryptedBackup = it }
                progress.report(TransferProgress(TransferPhase.DECRYPTING))
                val decryptResult = EncryptionHelper.decryptFile(backupFile, decryptedFile, password, strings)

                if (decryptResult.isFailure) {
                    decryptedFile.delete()
                    return Result.failure(decryptResult.exceptionOrNull()
                        ?: Exception(strings.get(R.string.backup_decryption_failed)))
                }

                android.util.Log.d("WebDavHelper", "Backup decrypted successfully")
                decryptedFile
            } else {
                backupFile
            }

            val databaseExportManifest = java.util.zip.ZipFile(zipFile).use { archive ->
                archive.getEntry("database_export.json")?.let { manifest ->
                    val bytes = archive.getInputStream(manifest).use {
                        takagi.ru.monica.data.NativeApiTokenAssets.readBounded(it, 64L * 1024)
                    }
                    try { bytes.toString(Charsets.UTF_8) } finally { bytes.fill(0) }
                }
            }
            val isDatabaseExport = databaseExportManifest != null
            val expectedNativeTokenCount = databaseExportManifest?.let {
                takagi.ru.monica.transfer.NativeTokenBackupAssets.expectedTokenCount(it)
            }
            detectedMonicaConfigEntries = runCatching {
                detectMonicaConfigEntries(zipFile)
            }.onFailure { error ->
                android.util.Log.w("WebDavHelper", "Failed to detect Monica config entries: ${error.javaClass.simpleName}")
                warnings.add(strings.get(R.string.backup_config_detection_failed))
            }.getOrDefault(emptyList())

            if (detectedMonicaConfigEntries.isNotEmpty() && restoreMonicaConfig == null) {
                return Result.failure(
                    MonicaConfigDecisionRequiredException(detectedMonicaConfigEntries, strings.get(R.string.backup_config_decision))
                )
            }

            val shouldRestoreMonicaConfig = restoreMonicaConfig != false

            if (!shouldRestoreMonicaConfig && detectedMonicaConfigEntries.isNotEmpty()) {
                warnings.add(strings.get(R.string.backup_report_skipped_count, strings.get(R.string.backup_component_settings), detectedMonicaConfigEntries.size))
            }

            val keepassRestoreTempDir = File(
                workspace.directory,
                "restore_keepass_${System.nanoTime()}",
            )

            RestoreParsedEntries().let { entries ->
                with(entries) {
                    // 3. 解压ZIP文件并读取JSON/CSV、密码历史和图片
                    progress.report(TransferProgress(TransferPhase.READING))
                    val zipEntryCount = java.util.zip.ZipFile(zipFile).use { archive ->
                        if (archive.getEntry("monica_partial_backup.json") != null) {
                            if (overwrite) return Result.failure(IllegalArgumentException(strings.get(R.string.passkey_partial_replace_blocked)))
                            warnings.add(strings.get(R.string.passkey_partial_restore_warning))
                        }
                        archive.size().toLong()
                    }
                    var readEntries = 0L
                    ZipInputStream(FileInputStream(zipFile).buffered()).use { zipIn ->
                        var entry = zipIn.nextEntry
                        while (entry != null) {
                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                            progress.report(TransferProgress(TransferPhase.READING, readEntries++, zipEntryCount))
                            // 防止Zip Slip漏洞
                            val entryName = entry.name.replace('\\', '/').substringAfterLast('/')
                            if (entryName.contains("..")) {
                                 android.util.Log.w("WebDavHelper", "Skipping unsafe zip entry")
                                 entry = zipIn.nextEntry
                                 continue
                            }

                            val tempFile = workspace.file("restore_${System.nanoTime()}_${entryName}")
                            FileOutputStream(tempFile).use { fileOut ->
                                zipIn.copyTo(fileOut)
                            }
                            zipIn.closeEntry()

                            try {
                                processRestoreBackupEntry(entry, tempFile, entryName, isDatabaseExport, importDataOnly,
                                    shouldRestoreMonicaConfig, expectedNativeTokenCount, isEncrypted, keepassRestoreTempDir,
                                    resolvedDecryptPassword, counters, entries, state)
                            } finally {
                                if (
                                    tempFile !in pendingWrites &&
                                    tempFile != passwordsCsvFile &&
                                    tempFile !in secureCsvFiles &&
                                    tempFile !in pendingPortableAttachmentPayloads.values
                                ) {
                                    tempFile.delete()
                                }
                            }

                            entry = zipIn.nextEntry
                        }
                    }

                    takagi.ru.monica.transfer.NativeTokenBackupAssets.validateArchive(
                        expectedNativeTokenCount, nativeTokenFileCount, nativeTokens)

                    // Validate all password sources before any database or category is restored.
                    try {
                        require(!duplicatePasswordCsv && backupPasswordCount == restoredPasswordCount)
                        val jsonCount = passwordPaths.size
                        expectedPasswordCount?.let { require(it == jsonCount) }
                        passwordsCsvFile?.let { csvFile ->
                            if (jsonCount == 0) {
                                val imported = importPasswordsFromCSV(csvFile)
                                require(expectedPasswordCount == null)
                                require(imported.passwords.none { it.id in passwordIds })
                                passwords.addAll(imported.passwords)
                                pendingCustomFields.putAll(imported.customFields)
                                backupPasswordCount += imported.passwords.size
                                restoredPasswordCount += imported.passwords.size
                            } else {
                                require(readPasswordCsv(csvFile, compareWith = entries) == jsonCount)
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        if (overwrite) return Result.failure(Exception(strings.get(R.string.backup_parse_replace_blocked)))
                        warnings.add(strings.get(R.string.backup_report_parse_failed, "JSON/CSV"))
                    } finally {
                        passwordsCsvFile?.delete()
                    }

                    val legacySecureItems = readLegacySecureItems(entries, counters)
                    val legacyNotes = legacySecureItems.count { it.itemType == ItemType.NOTE.name }

                    if (overwrite) {
                        if (failedItems.isNotEmpty()) {
                            return Result.failure(Exception(strings.get(R.string.backup_parse_replace_blocked)))
                        }
                        // Resolve folder IDs only after the archive is eligible for replacement.
                        val hasRestorableCoreData =
                            passwords.isNotEmpty() || passwordsWithMetadata.isNotEmpty() ||
                                secureItems.isNotEmpty() || legacySecureItems.isNotEmpty() ||
                                notesWithMetadata.isNotEmpty() || totpWithMetadata.isNotEmpty() ||
                                bankCardsWithMetadata.isNotEmpty() || documentsWithMetadata.isNotEmpty() ||
                                billingAddressesWithMetadata.isNotEmpty() || paymentAccountsWithMetadata.isNotEmpty() ||
                                passkeysWithMetadata.any { it.first.syncStatus != "REFERENCE" } ||
                                nativeTokens.isNotEmpty() || steamMaFiles.isNotEmpty()
                        if (!hasRestorableCoreData) {
                            return Result.failure(Exception(strings.get(R.string.backup_empty_replace_blocked)))
                        }
                    }

                    for ((file, write) in pendingWrites) {
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        try {
                            write()
                        } finally {
                            file.delete()
                        }
                    }
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    restoreStagedKeePassDatabases(
                        metadataById = pendingKeePassMetadata,
                        keyFilesById = pendingKeePassKeyFiles,
                        databaseFilesById = pendingKeePassDatabases,
                        invalidIds = invalidKeePassRestoreIds,
                        backupEncrypted = isEncrypted,
                        warnings = warnings,
                    )

                    // ✅ 解析分类并创建缺失的分类，同时处理跨类型文件夹归属
                    if (
                        passwordsWithMetadata.isNotEmpty() ||
                        notesWithMetadata.isNotEmpty() ||
                        totpWithMetadata.isNotEmpty() ||
                        bankCardsWithMetadata.isNotEmpty() ||
                        documentsWithMetadata.isNotEmpty() ||
                        billingAddressesWithMetadata.isNotEmpty() ||
                        paymentAccountsWithMetadata.isNotEmpty() ||
                        passkeysWithMetadata.isNotEmpty()
                    ) {
                        val database = takagi.ru.monica.data.PasswordDatabase.getDatabase(context)
                        val categoryDao = database.categoryDao()

                        // 获取当前所有分类
                        val existingCategories = if (importDataOnly) emptyList() else categoryDao.getDeviceSyncCategories()
                        val categoryByName = existingCategories.associateBy { it.name }.toMutableMap()

                        // 收集需要创建的分类名称
                        val categoryNamesToCreate = (passwordsWithMetadata.mapNotNull { it.second } +
                            notesWithMetadata.mapNotNull { it.second } +
                            totpWithMetadata.mapNotNull { it.second } +
                            bankCardsWithMetadata.mapNotNull { it.second } +
                            documentsWithMetadata.mapNotNull { it.second } +
                            billingAddressesWithMetadata.mapNotNull { it.second } +
                            paymentAccountsWithMetadata.mapNotNull { it.second } +
                            passkeysWithMetadata.mapNotNull { it.second })
                            .distinct()
                            .filter { !importDataOnly && it.isNotBlank() && !categoryByName.containsKey(it) }

                        // Restore a portable identity only on an unambiguous newly created local folder.
                        val folderIds = noteFolders.mapValues { (_, ids) -> ids.singleOrNull() }
                        val folderIdCounts = noteFolders.values.flatMap { it.filterNotNull() }.groupingBy { it }.eachCount()
                        // 创建缺失的分类
                        categoryNamesToCreate.forEach { categoryName ->
                            try {
                                val maxSortOrder = (categoryByName.values.maxOfOrNull { it.sortOrder } ?: 0) + 1
                                val newCategory = takagi.ru.monica.data.Category(
                                    name = categoryName,
                                    sortOrder = maxSortOrder
                                )
                                val uuid = folderIds[categoryName]?.takeIf {
                                    folderIdCounts[it] == 1 && runCatching { java.util.UUID.fromString(it).toString() == it }.getOrDefault(false)
                                }
                                categoryByName[categoryName] = database.withTransaction {
                                    val existing = categoryDao.findByNameForRestore(categoryName).firstOrNull()
                                    if (existing != null) return@withTransaction existing
                                    val id = categoryDao.insert(newCategory)
                                    if (uuid != null) DeviceRoomVaultMetadata.folderIdentity(database, id, uuid)
                                    newCategory.copy(id = id)
                                }
                            } catch (e: Exception) {
                                if (e is kotlinx.coroutines.CancellationException) throw e
                                android.util.Log.w("WebDavHelper", "Failed to create category: ${e.javaClass.simpleName}")
                            }
                        }

                        // 将密码与分类关联
                        passwordsWithMetadata.forEach { (entry, categoryName) ->
                            val categoryId = categoryName?.let { categoryByName[it]?.id }
                            val passwordEntry = entry.copy(categoryId = categoryId)
                            passwords.add(passwordEntry)
                        }

                        // 将笔记与分类关联
                        notesWithMetadata.forEach { (entry, categoryName) ->
                            val categoryId = categoryName?.let { categoryByName[it]?.id }
                            secureItems.add(entry.copy(categoryId = categoryId))
                        }

                        // 将验证器与分类关联
                        totpWithMetadata.forEach { (entry, categoryName) ->
                            val categoryId = categoryName?.let { categoryByName[it]?.id }
                            secureItems.add(entry.copy(categoryId = categoryId))
                        }

                        bankCardsWithMetadata.forEach { (entry, categoryName) ->
                            val categoryId = categoryName?.let { categoryByName[it]?.id }
                            secureItems.add(entry.copy(categoryId = categoryId))
                        }

                        documentsWithMetadata.forEach { (entry, categoryName) ->
                            val categoryId = categoryName?.let { categoryByName[it]?.id }
                            secureItems.add(entry.copy(categoryId = categoryId))
                        }

                        billingAddressesWithMetadata.forEach { (entry, categoryName) ->
                            val categoryId = categoryName?.let { categoryByName[it]?.id }
                            secureItems.add(entry.copy(categoryId = categoryId))
                        }

                        paymentAccountsWithMetadata.forEach { (entry, categoryName) ->
                            val categoryId = categoryName?.let { categoryByName[it]?.id }
                            secureItems.add(entry.copy(categoryId = categoryId))
                        }

                        // 将通行密钥与分类关联
                        passkeysWithMetadata.forEach { (entry, categoryName) ->
                            val categoryId = categoryName?.let { categoryByName[it]?.id }
                            passkeys.add(entry.copy(categoryId = categoryId))
                        }

                        android.util.Log.d(
                            "WebDavHelper",
                            "Resolved categories for passwords=${passwords.size}, secureItems=${secureItems.size}, passkeys=${passkeys.size}"
                        )
                    }

                    if (notesWithMetadata.isNotEmpty() && secureItems.isEmpty()) {
                        secureItems.addAll(notesWithMetadata.map { it.first })
                    }
                    if (totpWithMetadata.isNotEmpty() && secureItems.none { it.itemType == ItemType.TOTP.name }) {
                        secureItems.addAll(totpWithMetadata.map { it.first })
                    }
                    if (bankCardsWithMetadata.isNotEmpty() && secureItems.none { it.itemType == ItemType.BANK_CARD.name }) {
                        secureItems.addAll(bankCardsWithMetadata.map { it.first })
                    }
                    if (documentsWithMetadata.isNotEmpty() && secureItems.none { it.itemType == ItemType.DOCUMENT.name }) {
                        secureItems.addAll(documentsWithMetadata.map { it.first })
                    }
                    if (billingAddressesWithMetadata.isNotEmpty() && secureItems.none { it.itemType == ItemType.BILLING_ADDRESS.name }) {
                        secureItems.addAll(billingAddressesWithMetadata.map { it.first })
                    }
                    if (paymentAccountsWithMetadata.isNotEmpty() && secureItems.none { it.itemType == ItemType.PAYMENT_ACCOUNT.name }) {
                        secureItems.addAll(paymentAccountsWithMetadata.map { it.first })
                    }
                    if (passkeysWithMetadata.isNotEmpty() && passkeys.isEmpty()) {
                        passkeys.addAll(passkeysWithMetadata.map { it.first })
                    }

                    secureItems.addAll(legacySecureItems)

                    // P0修复：生成详细报告
                    if (backupPasswordCount == 0) {
                        backupPasswordCount = passwords.size
                    }
                    val normalizedSecureItems = secureItems.map(::normalizeRestoredTotpItem)
                    val totpItems = normalizedSecureItems.count { it.itemType == "TOTP" }
                    val cardItems = normalizedSecureItems.count { it.itemType == "BANK_CARD" }
                    val docItems = normalizedSecureItems.count { it.itemType == "DOCUMENT" }
                    val billingAddressItems = normalizedSecureItems.count { it.itemType == "BILLING_ADDRESS" }
                    val paymentAccountItems = normalizedSecureItems.count { it.itemType == "PAYMENT_ACCOUNT" }

                    val backupCounts = ItemCounts(
                        passwords = backupPasswordCount,
                        notes = backupNoteCount + legacyNotes + csvFailures.getOrDefault(ItemType.NOTE, 0),
                        totp = maxOf(backupTotpCount, totpItems) + csvFailures.getOrDefault(ItemType.TOTP, 0),
                        bankCards = (if (backupCardCount > 0) backupCardCount else cardItems) +
                            csvFailures.getOrDefault(ItemType.BANK_CARD, 0),
                        documents = (if (backupDocCount > 0) backupDocCount else docItems) +
                            csvFailures.getOrDefault(ItemType.DOCUMENT, 0),
                        billingAddresses = if (backupBillingAddressCount > 0) backupBillingAddressCount else billingAddressItems,
                        paymentAccounts = if (backupPaymentAccountCount > 0) backupPaymentAccountCount else paymentAccountItems,
                        passkeys = backupPasskeyCount,
                        steamMaFiles = backupSteamMaFileCount,
                        images = backupImageCount
                    )

                    val restoredCounts = ItemCounts(
                        passwords = passwords.size,
                        notes = restoredNoteCount + legacyNotes,
                        totp = totpItems,
                        bankCards = if (restoredCardCount > 0) restoredCardCount else cardItems,
                        documents = if (restoredDocCount > 0) restoredDocCount else docItems,
                        billingAddresses = if (restoredBillingAddressCount > 0) restoredBillingAddressCount else billingAddressItems,
                        paymentAccounts = if (restoredPaymentAccountCount > 0) restoredPaymentAccountCount else paymentAccountItems,
                        passkeys = restoredPasskeyCount,
                        steamMaFiles = restoredSteamMaFileCount,
                        images = restoredImageCount
                    )

                    if (backupPasskeyCount > 0) {
                        warnings.add(strings.get(R.string.backup_passkey_restored_count, restoredPasskeyCount, backupPasskeyCount))
                    }
                    if (missingPasskeyPrivateKeyCount > 0) {
                        warnings.add(
                            context.getString(
                                R.string.passkey_restore_private_keys_missing,
                                missingPasskeyPrivateKeyCount,
                            )
                        )
                    }

                    val report = RestoreReport(
                        success = failedItems.isEmpty(),
                        backupContains = backupCounts,
                        restoredSuccessfully = restoredCounts,
                        failedItems = failedItems,
                        warnings = warnings
                    )

                    val restored = RestoreResult(
                        overwriteLocal = overwrite,
                        content = BackupContent(
                            passwords = if (isDatabaseExport) passwords.map { entry ->
                                val security = takagi.ru.monica.security.SecurityManager(context)
                                entry.copy(password = security.encryptData(entry.password),
                                    authenticatorKey = if (entry.authenticatorKey.isEmpty()) "" else security.encryptData(entry.authenticatorKey))
                            } else passwords,
                            // Notes stay plain item data; the restore applier encrypts only the types that need it.
                            secureItems = if (isDatabaseExport) normalizedSecureItems.map { item ->
                                if (item.itemType == "TOTP" || item.itemType == "NOTE") item else item.copy(
                                    itemData = takagi.ru.monica.security.SecurityManager(context).encryptData(item.itemData))
                            } else normalizedSecureItems,
                            passkeys = passkeys,
                            steamMaFiles = steamMaFiles,
                            customFieldsMap = pendingCustomFields.toMap(),
                            passwordHistory = if (isDatabaseExport) passwordHistory.map { item ->
                                item.copy(password = takagi.ru.monica.security.SecurityManager(context).encryptData(item.password))
                            } else passwordHistory,
                            nativeTokens = nativeTokens,
                            attachments = pendingAttachments.toList(),
                            portableAttachments = takagi.ru.monica.attachments.backup.PortableAttachmentBackup.RestorePlan(
                                entries = pendingPortableAttachmentEntries.toList(),
                                payloads = pendingPortableAttachmentPayloads.toMap()
                            )
                        ),
                        report = report,
                        monicaConfigDetected = detectedMonicaConfigEntries.isNotEmpty(),
                        monicaConfigRestoreSkipped =
                            !shouldRestoreMonicaConfig && detectedMonicaConfigEntries.isNotEmpty(),
                        restoredMonicaConfigEntries =
                            if (shouldRestoreMonicaConfig) detectedMonicaConfigEntries.size else 0,
                        restartRecommended =
                            shouldRestoreMonicaConfig && detectedMonicaConfigEntries.isNotEmpty(),
                    )
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    val (payloads, cleanup) = workspace.handOff(pendingPortableAttachmentPayloads)
                    Result.success(restored.copy(content = restored.content.copy(
                        portableAttachments = restored.content.portableAttachments.copy(
                            payloads = payloads, temporaryFiles = cleanup))))
                        .also { state.handedOff = true }
                }
            }
        }
    }

    private suspend fun processRestoreBackupEntry(
        entry: java.util.zip.ZipEntry,
        tempFile: File,
        entryName: String,
        isDatabaseExport: Boolean,
        importDataOnly: Boolean,
        shouldRestoreMonicaConfig: Boolean,
        expectedNativeTokenCount: Int?,
        isEncrypted: Boolean,
        keepassRestoreTempDir: File,
        resolvedDecryptPassword: String?,
        counters: RestoreReadCounters,
        entries: RestoreParsedEntries,
        state: RestoreReadState,
    ) {
        with(counters) {
            with(entries) {
                // Normalize path separators for Windows compatibility
                val normalizedEntryName = entry.name.replace('\\', '/')
                val keePassEntry = KeePassBackupEntryPolicy.parse(normalizedEntryName)

                when {
                    normalizedEntryName == "monica_passwords.json" || normalizedEntryName == "database_export.json" -> {
                        require(!passwordManifestSeen && (normalizedEntryName == "database_export.json") == isDatabaseExport)
                        passwordManifestSeen = true
                        require(tempFile.length() <= 64 * 1024)
                        val manifest = Json.parseToJsonElement(tempFile.readText()).jsonObject
                        if (!isDatabaseExport) {
                            require(manifest["schemaVersion"].toString() == "1" && "passwordCount" in manifest)
                        }
                        expectedPasswordCount = manifest["passwordCount"]?.let { count ->
                            count.toString().toInt().also { require(it >= 0) }
                        }
                    }
                    isDatabaseExport && entryName == "native_api_tokens.json" -> {
                        nativeTokenFileCount++
                        if (expectedNativeTokenCount != null) require(normalizedEntryName == "native_api_tokens.json") {
                            "Native backup token file must be at the archive root"
                        }
                        require(tempFile.length() <= takagi.ru.monica.transfer.NativeTokenBackupAssets.MAX_JSON_BYTES) {
                            "Native token backup exceeds the supported size"
                        }
                        nativeTokens += takagi.ru.monica.transfer.NativeTokenBackupAssets.decode(tempFile.readText(Charsets.UTF_8))
                        takagi.ru.monica.transfer.NativeTokenBackupAssets.validate(nativeTokens)
                    }
                    (isDatabaseExport || !importDataOnly) &&
                        (normalizedEntryName == "trash/trash_passwords.json" || normalizedEntryName.endsWith("/trash/trash_passwords.json")) -> {
                        // Stage trash alongside live rows so replacement commits both
                        // together. Older full backups also use this root-level path.
                        val rows = org.json.JSONArray(tempFile.readText(Charsets.UTF_8))
                        for (i in 0 until rows.length()) {
                            val row = rows.getJSONObject(i)
                            val backup = Json { ignoreUnknownKeys = true }.decodeFromString<PasswordBackupEntry>(row.toString())
                            val restored = restorePasswordAsMonicaLocal(backup).copy(isDeleted = true,
                                deletedAt = row.optLong("deletedAt").takeIf { it > 0L }?.let(::Date))
                            require(passwordIds.add(backup.id))
                            passwordsWithMetadata += restored to backup.categoryName
                            if (backup.customFields.isNotEmpty()) pendingCustomFields[backup.id] = backup.customFields
                            backupPasswordCount++
                            restoredPasswordCount++
                        }
                    }
                    (isDatabaseExport || !importDataOnly) &&
                        (normalizedEntryName == "trash/trash_secure_items.json" || normalizedEntryName.endsWith("/trash/trash_secure_items.json")) -> {
                        val rows = org.json.JSONArray(tempFile.readText(Charsets.UTF_8))
                        for (i in 0 until rows.length()) {
                            val row = rows.getJSONObject(i)
                            val restored = DataExportImportManager.ExportItem(
                                id = row.getLong("id"), itemType = row.getString("itemType"), title = row.getString("title"),
                                itemData = row.getString("itemData"), notes = row.optString("notes"),
                                isFavorite = row.optBoolean("isFavorite"), imagePaths = row.optString("imagePaths"),
                                createdAt = row.getLong("createdAt"), updatedAt = row.getLong("updatedAt"),
                                sortOrder = row.optInt("sortOrder"), isDeleted = true,
                                deletedAt = row.optLong("deletedAt").takeIf { it > 0L },
                                isArchived = row.optBoolean("isArchived"),
                                archivedAt = row.optLong("archivedAt").takeIf { it > 0L })
                            secureItems += restored
                        }
                    }
                    importDataOnly && (
                        entryName.equals("categories.json", true) || entryName.equals("timeline_history.json", true) ||
                        entryName.endsWith("_generated_history.json", true) ||
                        normalizedEntryName.startsWith("trash/") || normalizedEntryName.contains("/trash/") ||
                        keePassEntry != null
                    ) -> Unit
                    !shouldRestoreMonicaConfig && isMonicaConfigEntry(
                        normalizeBackupEntryName(normalizedEntryName),
                        entryName,
                    ) -> {
                        // 用户选择不覆盖 Monica 配置，跳过该类条目。
                    }
                    // 优先收集JSON格式的密码文件
                    normalizedEntryName.contains("/passwords/") || normalizedEntryName.startsWith("passwords/") -> {
                        backupPasswordCount++
                        require(passwordPaths.add(normalizedEntryName))
                        val result = restorePasswordFromJson(tempFile, entries)
                        if (result != null) {
                            passwordsWithMetadata.add(result)  // ✅ 存储密码、分类名称和TOTP密钥
                            restoredPasswordCount++
                        } else {
                            failedItems.add(FailedItem(
                                id = 0,
                                type = strings.get(R.string.item_type_password),
                                title = entryName,
                                reason = strings.get(R.string.backup_report_parse_failed, "JSON")
                            ))
                        }
                    }
                    // 保存CSV文件路径，稍后处理（向后兼容）
                    entryName.equals("passwords.csv", ignoreCase = true) ||
                        (entryName.startsWith("Monica_", ignoreCase = true) && entryName.endsWith("_password.csv", ignoreCase = true)) -> {
                        if (passwordsCsvFile == null) passwordsCsvFile = tempFile
                        else duplicatePasswordCsv = true
                    }
                    entryName.equals("secure_items.csv", ignoreCase = true) ||
                        entryName.equals("backup.csv", ignoreCase = true) ||
                        (entryName.startsWith("Monica_", ignoreCase = true) && entryName.endsWith("_other.csv", ignoreCase = true)) ||
                        (entryName.startsWith("Monica_", ignoreCase = true) && entryName.endsWith("_totp.csv", ignoreCase = true)) ||
                        (entryName.startsWith("Monica_", ignoreCase = true) && entryName.endsWith("_cards_docs.csv", ignoreCase = true)) ||
                        (entryName.startsWith("Monica_", ignoreCase = true) && entryName.endsWith("_notes.csv", ignoreCase = true)) -> {
                        secureCsvFiles[tempFile] = entryName
                    }
                    normalizedEntryName.contains("/notes/") || normalizedEntryName.startsWith("notes/") -> {
                        backupNoteCount++
                        val noteItem = restoreNoteFromJson(tempFile, noteFolders)
                        if (noteItem != null) {
                            notesWithMetadata.add(noteItem)
                            restoredNoteCount++
                        } else {
                            failedItems.add(FailedItem(
                                id = 0,
                                type = strings.get(R.string.nav_notes),
                                title = entryName,
                                reason = strings.get(R.string.backup_report_parse_failed, "JSON")
                            ))
                        }
                    }
                    normalizedEntryName.contains("/bank_cards/") || normalizedEntryName.startsWith("bank_cards/") -> {
                        backupCardCount++
                        val bankCardItem = restoreCardWalletItemFromJson(tempFile, ItemType.BANK_CARD)
                        if (bankCardItem != null) {
                            bankCardsWithMetadata.add(bankCardItem)
                            restoredCardCount++
                        } else {
                            failedItems.add(FailedItem(
                                id = 0,
                                type = strings.get(R.string.item_type_bank_card),
                                title = entryName,
                                reason = strings.get(R.string.backup_report_parse_failed, "JSON")
                            ))
                        }
                    }
                    normalizedEntryName.contains("/documents/") || normalizedEntryName.startsWith("documents/") -> {
                        backupDocCount++
                        val documentItem = restoreCardWalletItemFromJson(tempFile, ItemType.DOCUMENT)
                        if (documentItem != null) {
                            documentsWithMetadata.add(documentItem)
                            restoredDocCount++
                        } else {
                            failedItems.add(FailedItem(
                                id = 0,
                                type = strings.get(R.string.item_type_document),
                                title = entryName,
                                reason = strings.get(R.string.backup_report_parse_failed, "JSON")
                            ))
                        }
                    }
                    normalizedEntryName.contains("/billing_addresses/") || normalizedEntryName.startsWith("billing_addresses/") -> {
                        backupBillingAddressCount++
                        val billingAddressItem = restoreCardWalletItemFromJson(tempFile, ItemType.BILLING_ADDRESS)
                        if (billingAddressItem != null) {
                            billingAddressesWithMetadata.add(billingAddressItem)
                            restoredBillingAddressCount++
                        } else {
                            failedItems.add(FailedItem(
                                id = 0,
                                type = strings.get(R.string.billing_address),
                                title = entryName,
                                reason = strings.get(R.string.backup_report_parse_failed, "JSON")
                            ))
                        }
                    }
                    normalizedEntryName.contains("/payment_accounts/") || normalizedEntryName.startsWith("payment_accounts/") -> {
                        backupPaymentAccountCount++
                        val paymentAccountItem = restoreCardWalletItemFromJson(tempFile, ItemType.PAYMENT_ACCOUNT)
                        if (paymentAccountItem != null) {
                            paymentAccountsWithMetadata.add(paymentAccountItem)
                            restoredPaymentAccountCount++
                        } else {
                            failedItems.add(FailedItem(
                                id = 0,
                                type = strings.get(R.string.payment_account),
                                title = entryName,
                                reason = strings.get(R.string.backup_report_parse_failed, "JSON")
                            ))
                        }
                    }
                    isSteamMaFileBackupEntry(normalizedEntryName) -> {
                        backupSteamMaFileCount++
                        val payload = restoreSteamMaFilePayload(tempFile)
                        if (payload != null) {
                            steamMaFiles.add(payload)
                            restoredSteamMaFileCount++
                        } else {
                            failedItems.add(
                                FailedItem(
                                    id = 0,
                                    type = STEAM_MAFILE_BACKUP_TYPE,
                                    title = entryName,
                                    reason = strings.get(R.string.backup_report_parse_failed, "maFile")
                                )
                            )
                        }
                    }
                    normalizedEntryName.contains("/authenticators/") ||
                        normalizedEntryName.startsWith("authenticators/") ||
                        normalizedEntryName.contains("/totp/") ||
                        normalizedEntryName.startsWith("totp/") -> {
                        backupTotpCount++
                        val totpItem = restoreTotpFromJson(tempFile)
                        if (totpItem != null) {
                            totpWithMetadata.add(totpItem)
                        } else {
                            failedItems.add(FailedItem(
                                id = 0,
                                type = strings.get(R.string.item_type_authenticator),
                                title = entryName,
                                reason = strings.get(R.string.backup_report_parse_failed, "JSON")
                            ))
                        }
                    }
                    normalizedEntryName.contains("/passkeys/") || normalizedEntryName.startsWith("passkeys/") -> {
                        backupPasskeyCount++
                        val passkey = restorePasskeyFromJson(tempFile)
                        if (passkey != null) {
                            passkeysWithMetadata.add(passkey)
                            if (passkey.first.syncStatus == "REFERENCE") {
                                missingPasskeyPrivateKeyCount++
                            } else {
                                restoredPasskeyCount++
                            }
                        } else {
                            failedItems.add(FailedItem(
                                id = 0,
                                type = strings.get(R.string.backup_content_passkeys),
                                title = entryName,
                                reason = strings.get(R.string.backup_report_parse_failed, "JSON")
                            ))
                        }
                    }
                    entryName.equals("password_history.json", ignoreCase = true) -> {
                        try {
                            val historyJson = tempFile.readText(Charsets.UTF_8)
                            val json = Json { ignoreUnknownKeys = true }
                            passwordHistory += json.decodeFromString(
                                kotlinx.serialization.builtins.ListSerializer(PasswordHistoryBackupEntry.serializer()),
                                historyJson
                            )
                        } catch (e: Exception) {
                            android.util.Log.w("WebDavHelper", "Failed to restore password history: ${e.javaClass.simpleName}")
                            warnings.add(strings.get(R.string.backup_report_restore_failed, strings.get(R.string.password_history_title), e.message ?: strings.get(R.string.import_data_unknown_error)))
                        }
                    }
                    entryName.endsWith("_generated_history.json", ignoreCase = true) -> pendingWrites[tempFile] = {
                        // 恢复密码生成历史
                        try {
                            val historyJson = tempFile.readText(Charsets.UTF_8)
                            val json = Json { ignoreUnknownKeys = true }
                            val history = json.decodeFromString<List<takagi.ru.monica.data.PasswordGenerationHistory>>(historyJson)
                            val historyManager = PasswordHistoryManager(context)
                            historyManager.importHistory(history)
                            android.util.Log.d("WebDavHelper", "Restored ${history.size} password generation history entries")
                        } catch (e: Exception) {
                            android.util.Log.w("WebDavHelper", "Failed to restore password generation history: ${e.javaClass.simpleName}")
                            warnings.add(strings.get(R.string.backup_report_restore_failed, strings.get(R.string.data_type_generator_history), e.message ?: strings.get(R.string.import_data_unknown_error)))
                        }
                    }
                    // ✅ 恢复分类数据
                    entryName.equals("categories.json", ignoreCase = true) -> pendingWrites[tempFile] = {
                        restoreCategoriesBackupEntry(tempFile, warnings)
                    }
                    // Ignore the retired timeline entry in older archives; restore other entries normally.
                    entryName.equals("timeline_history.json", ignoreCase = true) -> {
                        Unit
                    }
                    // ✅ 恢复回收站数据 - 密码
                    normalizedEntryName.contains("/trash/") && entryName.equals("trash_passwords.json", ignoreCase = true) -> pendingWrites[tempFile] = {
                        restoreTrashPasswordsBackupEntry(tempFile, warnings)
                    }
                    // ✅ 恢复回收站数据 - 安全项目
                    normalizedEntryName.contains("/trash/") && entryName.equals("trash_secure_items.json", ignoreCase = true) -> pendingWrites[tempFile] = {
                        restoreTrashSecureItemsBackupEntry(tempFile, warnings)
                    }
                    normalizedEntryName.contains("/password_icons/") || normalizedEntryName.startsWith("password_icons/") -> pendingWrites[tempFile] = {
                        try {
                            val iconDir = File(context.filesDir, "password_icons")
                            if (!iconDir.exists()) {
                                iconDir.mkdirs()
                            }
                            val destFile = File(iconDir, entryName)
                            tempFile.copyTo(destFile, overwrite = true)
                        } catch (e: Exception) {
                            warnings.add(strings.get(R.string.backup_report_file_restore_failed, entryName, e.message ?: strings.get(R.string.import_data_unknown_error)))
                        }
                    }
                    normalizedEntryName.startsWith(
                        "${takagi.ru.monica.attachments.backup.PortableAttachmentBackup.DIR_NAME}/"
                    ) -> {
                        try {
                            if (normalizedEntryName == takagi.ru.monica.attachments.backup.PortableAttachmentBackup.MANIFEST_ENTRY) {
                                val manifestText = tempFile.readText(Charsets.UTF_8)
                                val manifest = takagi.ru.monica.attachments.backup
                                    .PortableAttachmentBackup.decodeManifest(manifestText)
                                pendingPortableAttachmentEntries.addAll(manifest.entries.filter { it.isValid() })
                                android.util.Log.d(
                                    "WebDavHelper",
                                    "Collected portable attachments manifest: ${manifest.entries.size} entries"
                                )
                            } else {
                                pendingPortableAttachmentPayloads[normalizedEntryName] = tempFile
                                state.stagedAttachmentFiles += tempFile
                            }
                        } catch (e: Exception) {
                            android.util.Log.w(
                                "WebDavHelper",
                                "Failed to restore portable attachment entry : ${e.javaClass.simpleName}"
                            )
                            warnings.add(strings.get(R.string.backup_report_file_restore_failed, entryName, e.message ?: strings.get(R.string.import_data_unknown_error)))
                        }
                    }
                    normalizedEntryName.contains("/attachments/") || normalizedEntryName.startsWith("attachments/") -> pendingWrites[tempFile] = {
                        // 附件恢复：`attachments/<uuid>.enc` + `attachments/attachments_meta.json`
                        // 对应 spec Requirement 9.5 / 9.6
                        // 注意：密码的 id 在恢复时会重新分配，因此这里只落地 blob + 收集元数据，
                        // 真正的 attachments 表 upsert 等 BackupRestoreApplier 拿到 passwordIdMap 后再做。
                        try {
                            val leafName = entryName.substringAfterLast('/')
                            if (leafName.equals("attachments_meta.json", ignoreCase = true)) {
                                val manifestText = tempFile.readText(Charsets.UTF_8)
                                val manifest = takagi.ru.monica.attachments.backup
                                    .AttachmentBackupCodec.decode(manifestText)
                                pendingAttachments.addAll(manifest.entries)
                                android.util.Log.d(
                                    "WebDavHelper",
                                    "Collected attachments manifest: ${manifest.entries.size} entries"
                                )
                            } else if (leafName.endsWith(".enc")) {
                                val storageDir = File(context.filesDir, "secure_attachments")
                                if (!storageDir.exists()) storageDir.mkdirs()
                                val destFile = File(storageDir, leafName)
                                tempFile.copyTo(destFile, overwrite = true)
                            }
                        } catch (e: Exception) {
                            android.util.Log.w(
                                "WebDavHelper",
                                "Failed to restore attachment entry : ${e.javaClass.simpleName}"
                            )
                            warnings.add(strings.get(R.string.backup_report_file_restore_failed, entryName, e.message ?: strings.get(R.string.import_data_unknown_error)))
                        }
                    }
                    normalizedEntryName.contains("/images/") || entryName.endsWith(".enc") -> pendingWrites[tempFile] = {
                        backupImageCount++
                        // 恢复图片文件
                        try {
                            val imageDir = File(context.filesDir, "secure_images")
                            if (!imageDir.exists()) {
                                imageDir.mkdirs()
                            }
                            val destFile = File(imageDir, entryName)
                            tempFile.copyTo(destFile, overwrite = true)
                            android.util.Log.d("WebDavHelper", "Restored image file: $entryName")
                            restoredImageCount++  // P0修复：记录成功
                        } catch (e: Exception) {
                            android.util.Log.w("WebDavHelper", "Failed to restore image file : ${e.javaClass.simpleName}")
                            // P0修复：记录失败
                            warnings.add(strings.get(R.string.backup_report_file_restore_failed, entryName, e.message ?: strings.get(R.string.import_data_unknown_error)))
                        }
                    }
                    // ✅ 恢复常用账号信息（兼容旧根目录与新的 monica_config 目录）
                    normalizedEntryName == "monica_config/common_account.json" ||
                        entryName.equals("common_account.json", ignoreCase = true) -> pendingWrites[tempFile] = {
                        restoreCommonAccountConfigEntry(tempFile, warnings)
                    }
                    // ✅ 恢复 Monica 自动填充屏蔽字段配置
                    normalizedEntryName == "monica_config/autofill_blocked_fields.json" -> pendingWrites[tempFile] = {
                        restoreAutofillBlockedFieldsEntry(tempFile, warnings)
                    }
                    normalizedEntryName == "monica_config/autofill_save_blocked_targets.json" -> pendingWrites[tempFile] = {
                        restoreAutofillSaveBlockedTargetsEntry(tempFile, warnings)
                    }
                    normalizedEntryName == "monica_config/autofill_blacklist.json" -> pendingWrites[tempFile] = {
                        restoreAutofillBlacklistEntry(tempFile, warnings)
                    }
                    normalizedEntryName == "monica_config/bitwarden_vaults.json" ||
                        entryName.equals("bitwarden_vaults.json", ignoreCase = true) -> pendingWrites[tempFile] = {
                        restoreBitwardenConfigEntry(tempFile, warnings, resolvedDecryptPassword)
                    }
                    normalizedEntryName == "monica_config/page_adjustment_settings.json" -> pendingWrites[tempFile] = {
                        restorePageAdjustmentEntry(tempFile, warnings)
                    }
                    normalizedEntryName == "monica_config/security_questions.json" -> pendingWrites[tempFile] = {
                        restoreSecurityQuestionsEntry(tempFile, warnings)
                    }
                    // ✅ 恢复 Monica 旧版聚合配置（兼容 monica_config.json）
                    normalizedEntryName == "monica_config/monica_config.json" -> pendingWrites[tempFile] = {
                        restoreLegacyMonicaConfigEntry(tempFile, warnings, resolvedDecryptPassword)
                    }
                    // ✅ 恢复 WebDAV 连接配置（新文件与旧版 webdav_config.json 均兼容）
                    normalizedEntryName == "monica_config/webdav_connection.json" ||
                        entryName.equals("webdav_config.json", ignoreCase = true) -> pendingWrites[tempFile] = {
                        restoreWebDavConnectionEntry(tempFile, warnings, resolvedDecryptPassword)
                    }
                    entryName.equals("keepass_webdav_config.json", ignoreCase = true) -> {
                        // KeePass WebDAV 已下线，不再恢复该配置文件。
                        warnings.add(strings.get(R.string.backup_legacy_keepass_config_skipped))
                    }
                    // ✅ 恢复 KeePass 数据库（恢复为内部存储）
                    keePassEntry != null -> {
                        try {
                            val dbId = keePassEntry.databaseId
                            if (dbId in invalidKeePassRestoreIds) {
                                // 同一数据库出现重复条目时拒绝整个集合，避免顺序决定最终凭据。
                            } else {
                                when (keePassEntry.kind) {
                                    KeePassBackupEntryPolicy.Kind.METADATA -> {
                                        val metadata = Json { ignoreUnknownKeys = true }
                                            .decodeFromString<KeePassDatabaseBackupEntry>(
                                                tempFile.readText(Charsets.UTF_8),
                                            )
                                        if (metadata.id != 0L && metadata.id != dbId) {
                                            throw IllegalArgumentException(strings.get(R.string.backup_keepass_id_mismatch))
                                        }
                                        if (pendingKeePassMetadata.put(dbId, metadata) != null) {
                                            invalidKeePassRestoreIds += dbId
                                            pendingKeePassMetadata.remove(dbId)
                                            warnings.add(strings.get(R.string.backup_keepass_duplicate_metadata, dbId))
                                        }
                                    }

                                    KeePassBackupEntryPolicy.Kind.KEY_FILE -> {
                                        if (!isEncrypted) {
                                            throw SecurityException(strings.get(R.string.backup_keepass_key_encryption_required))
                                        }
                                        if (pendingKeePassKeyFiles.put(dbId, tempFile.readBytes()) != null) {
                                            invalidKeePassRestoreIds += dbId
                                            pendingKeePassKeyFiles.remove(dbId)
                                            warnings.add(strings.get(R.string.backup_keepass_duplicate_keys, dbId))
                                        }
                                    }

                                    KeePassBackupEntryPolicy.Kind.DATABASE -> {
                                        if (pendingKeePassDatabases.containsKey(dbId)) {
                                            invalidKeePassRestoreIds += dbId
                                            pendingKeePassDatabases.remove(dbId)?.delete()
                                            warnings.add(strings.get(R.string.backup_keepass_duplicate_files, dbId))
                                        } else {
                                            keepassRestoreTempDir.mkdirs()
                                            val stagedFile = File(
                                                keepassRestoreTempDir,
                                                "keepass_${dbId}_${System.nanoTime()}.kdbx",
                                            )
                                            tempFile.copyTo(stagedFile, overwrite = false)
                                            pendingKeePassDatabases[dbId] = stagedFile
                                        }
                                    }
                                }
                            }
                        } catch (e: Exception) {
                            invalidKeePassRestoreIds += keePassEntry.databaseId
                            android.util.Log.w("WebDavHelper", "Failed to stage KeePass file: ${e.javaClass.simpleName}")
                            warnings.add(strings.get(R.string.backup_report_restore_failed, strings.get(R.string.backup_component_keepass_files), e.message ?: strings.get(R.string.import_data_unknown_error)))
                        }
                    }
                }
            }
        }
    }

    private suspend fun restoreCategoriesBackupEntry(
        tempFile: File,
        warnings: MutableList<String>,
    ) {
        try {
            val categoriesJson = tempFile.readText(Charsets.UTF_8)
            val json = Json { ignoreUnknownKeys = true }
            val categoryBackups = json.decodeFromString<List<CategoryBackupEntry>>(categoriesJson)

            val database = takagi.ru.monica.data.PasswordDatabase.getDatabase(context)
            val categoryDao = database.categoryDao()

            // 导入分类（保持原ID以保持与密码的关联）
            categoryBackups.forEach { backup ->
                try {
                    // 检查分类是否已存在
                    val existingCategories = categoryDao.getAllCategories().first()
                    val exists = existingCategories.any { it.id == backup.id || it.name == backup.name }
                    if (!exists) {
                        categoryDao.insert(takagi.ru.monica.data.Category(
                            id = backup.id,
                            name = backup.name,
                            sortOrder = backup.sortOrder
                        ))
                    }
                } catch (e: Exception) {
                    android.util.Log.w("WebDavHelper", "Failed to import category: ${e.javaClass.simpleName}")
                }
            }
            android.util.Log.d("WebDavHelper", "Restored ${categoryBackups.size} categories")
        } catch (e: Exception) {
            android.util.Log.w("WebDavHelper", "Failed to restore categories: ${e.javaClass.simpleName}")
            warnings.add(strings.get(R.string.backup_report_restore_failed, strings.get(R.string.category), e.message ?: strings.get(R.string.import_data_unknown_error)))
        }
    }

    private suspend fun restoreTrashPasswordsBackupEntry(
        tempFile: File,
        warnings: MutableList<String>,
    ) {
        try {
            val trashJson = tempFile.readText(Charsets.UTF_8)
            val json = Json { ignoreUnknownKeys = true }
            val trashPasswordBackups = json.decodeFromString<List<TrashPasswordBackupEntry>>(trashJson)

            if (trashPasswordBackups.isNotEmpty()) {
                val database = takagi.ru.monica.data.PasswordDatabase.getDatabase(context)
                val passwordEntryDao = database.passwordEntryDao()

                // 获取现有的已删除密码用于去重
                val existingDeletedPasswords = passwordEntryDao.getDeletedEntriesSync()
                val existingTitles = existingDeletedPasswords.map { "${it.title}_${it.createdAt.time}" }.toSet()

                var importedCount = 0
                trashPasswordBackups.forEach { backup ->
                    val key = "${backup.title}_${backup.createdAt}"
                    if (key !in existingTitles) {
                        try {
                            val entry = PasswordEntry(
                                id = 0, // 使用新ID
                                title = backup.title,
                                username = backup.username,
                                password = backup.password,
                                website = backup.website,
                                notes = backup.notes,
                                isFavorite = backup.isFavorite,
                                categoryId = backup.categoryId,
                                email = backup.email,
                                phone = backup.phone,
                                sortOrder = backup.sortOrder, appPackageName = backup.appPackageName,
                                appName = backup.appName, boundNoteId = backup.boundNoteId,
                                addressLine = backup.addressLine, city = backup.city, state = backup.state,
                                zipCode = backup.zipCode, country = backup.country,
                                creditCardNumber = backup.creditCardNumber, creditCardHolder = backup.creditCardHolder,
                                creditCardExpiry = backup.creditCardExpiry, creditCardCVV = backup.creditCardCVV,
                                isArchived = backup.isArchived, archivedAt = backup.archivedAt?.let(::Date),
                                wifiMetadata = backup.wifiMetadata,
                                createdAt = java.util.Date(backup.createdAt),
                                updatedAt = java.util.Date(backup.updatedAt),
                                authenticatorKey = backup.authenticatorKey,
                                passkeyBindings = backup.passkeyBindings,
                                sshKeyData = backup.sshKeyData,
                                passwordGroupId = backup.passwordGroupId,
                                isDeleted = true,
                                deletedAt = backup.deletedAt?.let { java.util.Date(it) },
                                // ✅ 第三方登录(SSO)字段
                                loginType = backup.loginType,
                                ssoProvider = backup.ssoProvider,
                                ssoRefEntryId = backup.ssoRefEntryId,
                                customIconType = backup.customIconType,
                                customIconValue = backup.customIconValue,
                                customIconUpdatedAt = backup.customIconUpdatedAt
                            )
                            passwordEntryDao.insertPasswordEntry(entry)
                            importedCount++
                        } catch (e: Exception) {
                            android.util.Log.w("WebDavHelper", "Failed to restore trash password: ${e.javaClass.simpleName}")
                        }
                    }
                }
                android.util.Log.d("WebDavHelper", "Restored $importedCount trash passwords (${trashPasswordBackups.size - importedCount} duplicates skipped)")
            }
        } catch (e: Exception) {
            android.util.Log.w("WebDavHelper", "Failed to restore trash passwords: ${e.javaClass.simpleName}")
            warnings.add(strings.get(R.string.backup_report_restore_failed, strings.get(R.string.backup_component_recycle_passwords), e.message ?: strings.get(R.string.import_data_unknown_error)))
        }
    }

    private suspend fun restoreTrashSecureItemsBackupEntry(
        tempFile: File,
        warnings: MutableList<String>,
    ) {
        try {
            val trashJson = tempFile.readText(Charsets.UTF_8)
            val json = Json { ignoreUnknownKeys = true }
            val trashSecureItemBackups = json.decodeFromString<List<TrashSecureItemBackupEntry>>(trashJson)

            if (trashSecureItemBackups.isNotEmpty()) {
                val database = takagi.ru.monica.data.PasswordDatabase.getDatabase(context)
                val secureItemDao = database.secureItemDao()

                // 获取现有的已删除安全项用于去重
                val existingDeletedItems = secureItemDao.getDeletedItemsSync()
                val existingKeys = existingDeletedItems.map { "${it.title}_${it.createdAt.time}" }.toSet()

                var importedCount = 0
                trashSecureItemBackups.forEach { backup ->
                    val key = "${backup.title}_${backup.createdAt}"
                    if (key !in existingKeys) {
                        try {
                            val itemType = SecureItemRestoreTypeResolver.resolve(
                                rawType = backup.itemType,
                                itemData = backup.itemData
                            ) ?: ItemType.NOTE
                            val item = SecureItem(
                                id = 0, // 使用新ID
                                title = backup.title,
                                itemType = itemType,
                                itemData = backup.itemData,
                                notes = backup.notes,
                                isFavorite = backup.isFavorite,
                                imagePaths = backup.imagePaths,
                                createdAt = java.util.Date(backup.createdAt),
                                updatedAt = java.util.Date(backup.updatedAt),
                                isDeleted = true,
                                deletedAt = backup.deletedAt?.let { java.util.Date(it) },
                                isArchived = backup.isArchived,
                                archivedAt = backup.archivedAt?.let { java.util.Date(it) },
                                categoryId = backup.categoryId
                            )
                            secureItemDao.insertItem(item)
                            importedCount++
                        } catch (e: Exception) {
                            android.util.Log.w("WebDavHelper", "Failed to restore trash item: ${e.javaClass.simpleName}")
                        }
                    }
                }
                android.util.Log.d("WebDavHelper", "Restored $importedCount trash secure items (${trashSecureItemBackups.size - importedCount} duplicates skipped)")
            }
        } catch (e: Exception) {
            android.util.Log.w("WebDavHelper", "Failed to restore trash secure items: ${e.javaClass.simpleName}")
            warnings.add(strings.get(R.string.backup_report_restore_failed, strings.get(R.string.backup_component_recycle_items), e.message ?: strings.get(R.string.import_data_unknown_error)))
        }
    }

    // Keep archive dispatch small; each configuration entry retains its original error boundary.
    private suspend fun restoreCommonAccountConfigEntry(
        tempFile: File,
        warnings: MutableList<String>,
    ) {
        try {
            val commonAccountJson = tempFile.readText(Charsets.UTF_8)
            val json = Json { ignoreUnknownKeys = true }
            val commonAccountBackup = json.decodeFromString<CommonAccountBackupEntry>(commonAccountJson)

            val commonAccountPreferences = takagi.ru.monica.data.CommonAccountPreferences(context)
            val currentInfo = commonAccountPreferences.commonAccountInfo.first()

            // 只有当本地对应字段为空时才恢复，保护用户本地更新的数据
            if (currentInfo.email.isEmpty() && commonAccountBackup.email.isNotEmpty()) {
                commonAccountPreferences.setDefaultEmail(commonAccountBackup.email)
            }
            if (currentInfo.phone.isEmpty() && commonAccountBackup.phone.isNotEmpty()) {
                commonAccountPreferences.setDefaultPhone(commonAccountBackup.phone)
            }
            if (currentInfo.username.isEmpty() && commonAccountBackup.username.isNotEmpty()) {
                commonAccountPreferences.setDefaultUsername(commonAccountBackup.username)
            }
            // autoFillEnabled 只有在当前未启用且备份启用时才恢复
            if (!currentInfo.autoFillEnabled && commonAccountBackup.autoFillEnabled) {
                commonAccountPreferences.setAutoFillEnabled(true)
            }
            if (currentInfo.billingAddress.isEmpty() && commonAccountBackup.billingAddress.isNotBlank()) {
                val restoredBillingAddress = CardWalletDataCodec.parseBillingAddress(
                    commonAccountBackup.billingAddress
                )
                if (!restoredBillingAddress.isEmpty()) {
                    commonAccountPreferences.setBillingAddress(restoredBillingAddress)
                }
            }

            // 恢复模板：采用合并模式，不覆盖本地，仅补充缺失模板
            val currentTemplates = commonAccountPreferences.templatesFlow.first()
            val backupTemplates = commonAccountBackup.templates.mapNotNull { backupTemplate ->
                val content = backupTemplate.content.trim()
                if (content.isEmpty()) return@mapNotNull null
                takagi.ru.monica.data.CommonAccountTemplate(
                    id = backupTemplate.id.trim().ifEmpty {
                        java.util.UUID.randomUUID().toString()
                    },
                    type = backupTemplate.type.trim(),
                    title = "",
                    content = content
                ).normalized()
            }
            if (backupTemplates.isNotEmpty()) {
                val mergedTemplates = (currentTemplates + backupTemplates)
                    .map { it.normalized() }
                    .filter { it.content.isNotBlank() }
                    .distinctBy {
                        "${it.type.trim().lowercase(Locale.ROOT)}|" +
                            it.content.trim().lowercase(Locale.ROOT)
                    }
                if (mergedTemplates != currentTemplates) {
                    commonAccountPreferences.setTemplates(mergedTemplates)
                }
            }

            android.util.Log.d(
                "WebDavHelper",
                "Restored common account info (merge mode, templates=${commonAccountBackup.templates.size})"
            )
        } catch (e: Exception) {
            android.util.Log.w("WebDavHelper", "Failed to restore common account info: ${e.javaClass.simpleName}")
            warnings.add(strings.get(R.string.backup_report_restore_failed, strings.get(R.string.backup_component_common_accounts), e.message ?: strings.get(R.string.import_data_unknown_error)))
        }
    }

    private suspend fun restoreAutofillBlockedFieldsEntry(
        tempFile: File,
        warnings: MutableList<String>,
    ) {
        try {
            val autofillConfigJson = tempFile.readText(Charsets.UTF_8)
            val json = Json { ignoreUnknownKeys = true }
            val autofillConfigBackup = json.decodeFromString<AutofillBlockedFieldsBackupEntry>(autofillConfigJson)
            val autofillBlockedFieldRecords = autofillConfigBackup.blockedFieldSignatures
                .mapNotNull { backup ->
                    backup.signatureKey
                        .trim()
                        .takeIf { it.isNotBlank() }
                        ?.let { signatureKey ->
                            AutofillPreferences.BlockedFieldSignatureRecord(
                                signatureKey = signatureKey,
                                packageName = backup.packageName?.trim()?.ifBlank { null },
                                webDomain = backup.webDomain?.trim()?.ifBlank { null },
                                hints = backup.hints,
                                blockedAt = backup.blockedAt,
                            )
                        }
                }
            if (autofillBlockedFieldRecords.isNotEmpty()) {
                AutofillPreferences(context).importBlockedFieldSignatureRecords(autofillBlockedFieldRecords)
                warnings.add(strings.get(R.string.backup_report_restored_count, strings.get(R.string.autofill_blocked_fields_title), autofillBlockedFieldRecords.size))
            }
        } catch (e: Exception) {
            android.util.Log.w("WebDavHelper", "Failed to restore blocked autofill fields: ${e.javaClass.simpleName}")
            warnings.add(strings.get(R.string.backup_report_restore_failed, strings.get(R.string.autofill_blocked_fields_title), e.message ?: strings.get(R.string.import_data_unknown_error)))
        }
    }

    private suspend fun restoreAutofillSaveBlockedTargetsEntry(
        tempFile: File,
        warnings: MutableList<String>,
    ) {
        try {
            val saveBlockedTargetsJson = tempFile.readText(Charsets.UTF_8)
            val json = Json { ignoreUnknownKeys = true }
            val saveBlockedTargetsBackup =
                json.decodeFromString<AutofillSaveBlockedTargetsBackupEntry>(
                    saveBlockedTargetsJson
                )
            if (saveBlockedTargetsBackup.blockedTargets.isNotEmpty()) {
                AutofillPreferences(context).importSaveBlockedTargets(
                    saveBlockedTargetsBackup.blockedTargets,
                )
                warnings.add(strings.get(R.string.backup_report_restored_count, strings.get(R.string.autofill_save_blocked_targets_title), saveBlockedTargetsBackup.blockedTargets.size))
            }
        } catch (e: Exception) {
            android.util.Log.w("WebDavHelper", "Failed to restore save-blocked targets: ${e.javaClass.simpleName}")
            warnings.add(strings.get(R.string.backup_report_restore_failed, strings.get(R.string.autofill_save_blocked_targets_title), e.message ?: strings.get(R.string.import_data_unknown_error)))
        }
    }

    private suspend fun restoreAutofillBlacklistEntry(
        tempFile: File,
        warnings: MutableList<String>,
    ) {
        try {
            val autofillBlacklistJson = tempFile.readText(Charsets.UTF_8)
            val json = Json { ignoreUnknownKeys = true }
            val autofillBlacklistBackup =
                json.decodeFromString<AutofillBlacklistBackupEntry>(
                    autofillBlacklistJson
                )
            val normalizedPackages = autofillBlacklistBackup.packages
                .mapNotNull { it.trim().takeIf { packageName -> packageName.isNotBlank() } }
                .toSet()
            AutofillPreferences(context).apply {
                setBlacklistEnabled(autofillBlacklistBackup.enabled)
                setBlacklistPackages(normalizedPackages)
            }
            warnings.add(strings.get(R.string.backup_report_restored_count, strings.get(R.string.autofill_blacklist_title), normalizedPackages.size))
        } catch (e: Exception) {
            android.util.Log.w("WebDavHelper", "Failed to restore autofill blacklist: ${e.javaClass.simpleName}")
            warnings.add(strings.get(R.string.backup_report_restore_failed, strings.get(R.string.autofill_blacklist_title), e.message ?: strings.get(R.string.import_data_unknown_error)))
        }
    }

    private suspend fun restoreBitwardenConfigEntry(
        tempFile: File,
        warnings: MutableList<String>,
        resolvedDecryptPassword: String?,
    ) {
        try {
            val bitwardenVaultsJson = tempFile.readText(Charsets.UTF_8)
            val json = Json { ignoreUnknownKeys = true }
            val bitwardenVaultsBackup = json.decodeFromString<BitwardenVaultsBackupEntry>(bitwardenVaultsJson)
            val restoredCount = restoreBitwardenVaultBackups(
                bitwardenVaultsBackup.vaults,
                resolvedDecryptPassword,
                warnings,
            )
            if (restoredCount > 0) {
                warnings.add(strings.get(R.string.backup_bitwarden_restored_locked, restoredCount))
            }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) {
            android.util.Log.w("WebDavHelper", "Failed to restore Bitwarden configuration")
            warnings.add(strings.get(R.string.backup_report_restore_failed, "Bitwarden", strings.get(R.string.import_data_unknown_error)))
        }
    }

    private suspend fun restorePageAdjustmentEntry(
        tempFile: File,
        warnings: MutableList<String>,
    ) {
        try {
            val pageAdjustmentSettingsJson = tempFile.readText(Charsets.UTF_8)
            val json = Json { ignoreUnknownKeys = true }
            val pageAdjustmentBackup =
                json.decodeFromString<PageAdjustmentSettingsBackupEntry>(
                    pageAdjustmentSettingsJson
                )
            SettingsManager(context).importPageAdjustmentSettings(
                PageAdjustmentSettingsSnapshot(
                    passwordListQuickFiltersEnabled =
                        pageAdjustmentBackup.passwordListQuickFiltersEnabled,
                    passwordListQuickFilterItems =
                        pageAdjustmentBackup.passwordListQuickFilterItems,
                    passwordListCategoryQuickFiltersEnabled =
                        pageAdjustmentBackup.passwordListCategoryQuickFiltersEnabled,
                    passwordListQuickFoldersEnabled =
                        pageAdjustmentBackup.passwordListQuickFoldersEnabled,
                    passwordListQuickFolderStyle =
                        pageAdjustmentBackup.passwordListQuickFolderStyle,
                    passwordListQuickFolderPathBannerEnabled =
                        pageAdjustmentBackup.passwordListQuickFolderPathBannerEnabled,
                    passwordListSystemBackToParentFolderEnabled =
                        pageAdjustmentBackup.passwordListSystemBackToParentFolderEnabled,
                    addButtonBehaviorMode =
                        pageAdjustmentBackup.addButtonBehaviorMode,
                    addButtonMenuOrder =
                        pageAdjustmentBackup.addButtonMenuOrder,
                    addButtonMenuEnabledActions =
                        pageAdjustmentBackup.addButtonMenuEnabledActions,
                    passwordPageAggregateEnabled =
                        pageAdjustmentBackup.passwordPageAggregateEnabled,
                    passwordPageVisibleContentTypes =
                        pageAdjustmentBackup.passwordPageVisibleContentTypes,
                    categorySelectionUiMode =
                        pageAdjustmentBackup.categorySelectionUiMode,
                    colorSettingsVersion =
                        pageAdjustmentBackup.colorSettingsVersion,
                    oledPureBlackEnabled =
                        pageAdjustmentBackup.oledPureBlackEnabled,
                    colorScheme =
                        pageAdjustmentBackup.colorScheme,
                    customPrimaryColor =
                        pageAdjustmentBackup.customPrimaryColor,
                    customSecondaryColor =
                        pageAdjustmentBackup.customSecondaryColor,
                    customTertiaryColor =
                        pageAdjustmentBackup.customTertiaryColor,
                    customNeutralColor =
                        pageAdjustmentBackup.customNeutralColor,
                    customNeutralVariantColor =
                        pageAdjustmentBackup.customNeutralVariantColor,
                    paletteAdjustments = pageAdjustmentBackup.paletteAdjustments,
                    dockShortcuts = pageAdjustmentBackup.dockShortcuts,
                    bottomNavSettingsVersion =
                        pageAdjustmentBackup.bottomNavSettingsVersion,
                    bottomNavOrder =
                        pageAdjustmentBackup.bottomNavOrder,
                    bottomNavVisibilityVaultV2 =
                        pageAdjustmentBackup.bottomNavVisibilityVaultV2,
                    bottomNavVisibilityPasswords =
                        pageAdjustmentBackup.bottomNavVisibilityPasswords,
                    bottomNavVisibilityAuthenticator =
                        pageAdjustmentBackup.bottomNavVisibilityAuthenticator,
                    bottomNavVisibilityCardWallet =
                        pageAdjustmentBackup.bottomNavVisibilityCardWallet,
                    bottomNavVisibilityGenerator =
                        pageAdjustmentBackup.bottomNavVisibilityGenerator,
                    bottomNavVisibilityNotes =
                        pageAdjustmentBackup.bottomNavVisibilityNotes,
                    bottomNavVisibilitySend =
                        pageAdjustmentBackup.bottomNavVisibilitySend,
                    bottomNavVisibilityPasskey =
                        pageAdjustmentBackup.bottomNavVisibilityPasskey,
                    bottomNavVisibilitySteam =
                        pageAdjustmentBackup.bottomNavVisibilitySteam,
                    autoHideBottomNavWhenSingleTab =
                        pageAdjustmentBackup.autoHideBottomNavWhenSingleTab,
                    passwordListQuickAccessEnabled =
                        pageAdjustmentBackup.passwordListQuickAccessEnabled,
                    passwordListTopModulesOrder =
                        pageAdjustmentBackup.passwordListTopModulesOrder,
                    passwordCardDisplayMode =
                        pageAdjustmentBackup.passwordCardDisplayMode,
                    passwordCardDisplayFields =
                        pageAdjustmentBackup.passwordCardDisplayFields,
                    passwordCardShowAuthenticator =
                        pageAdjustmentBackup.passwordCardShowAuthenticator,
                    passwordCardHideOtherContentWhenAuthenticator =
                        pageAdjustmentBackup.passwordCardHideOtherContentWhenAuthenticator,
                    stackCardMode = pageAdjustmentBackup.stackCardMode,
                    walletStackLoopEnabled = pageAdjustmentBackup.walletStackLoopEnabled,
                    passwordGroupMode = pageAdjustmentBackup.passwordGroupMode,
                    passwordWebsiteStackMatchMode =
                        pageAdjustmentBackup.passwordWebsiteStackMatchMode,
                    authenticatorCardDisplayFields =
                        pageAdjustmentBackup.authenticatorCardDisplayFields,
                    authenticatorCardHideCodeByDefault =
                        pageAdjustmentBackup.authenticatorCardHideCodeByDefault,
                    authenticatorLayoutMode =
                        pageAdjustmentBackup.authenticatorLayoutMode,
                    authenticatorSortMode = pageAdjustmentBackup.authenticatorSortMode,
                    vaultListSort = pageAdjustmentBackup.vaultListSort,
                    vaultV2LayoutMode =
                        pageAdjustmentBackup.vaultV2LayoutMode,
                    autoFocusSearchOnStartup = pageAdjustmentBackup.autoFocusSearchOnStartup,
                    vaultOverviewEnabled = pageAdjustmentBackup.vaultOverviewEnabled,
                    vaultOverviewConfig = pageAdjustmentBackup.vaultOverviewConfig,
                    validatorProgressBarStyle =
                        pageAdjustmentBackup.validatorProgressBarStyle,
                    validatorUnifiedProgressBar =
                        pageAdjustmentBackup.validatorUnifiedProgressBar,
                    validatorSmoothProgress =
                        pageAdjustmentBackup.validatorSmoothProgress,
                    validatorVibrationEnabled =
                        pageAdjustmentBackup.validatorVibrationEnabled,
                    hapticFeedbackEnabled =
                        pageAdjustmentBackup.hapticFeedbackEnabled,
                    hapticFeedbackStrength = pageAdjustmentBackup.hapticFeedbackStrength.coerceIn(1, 2),
                    copyNextCodeWhenExpiring =
                        pageAdjustmentBackup.copyNextCodeWhenExpiring,
                    securityAnalysisAutoEnabled =
                        pageAdjustmentBackup.securityAnalysisAutoEnabled,
                    passwordDetailSecurityAnalysisEnabled =
                        pageAdjustmentBackup.passwordDetailSecurityAnalysisEnabled,
                    steamMiniProfileBackgroundEnabled =
                        pageAdjustmentBackup.steamMiniProfileBackgroundEnabled,
                    autofillKeepUnlocked = pageAdjustmentBackup.autofillKeepUnlocked,
                    autofillAuthRequired =
                        pageAdjustmentBackup.autofillAuthRequired,
                    iconCardsEnabled = pageAdjustmentBackup.iconCardsEnabled,
                    appLauncherIcon = pageAdjustmentBackup.appLauncherIcon,
                    appLauncherLabel = pageAdjustmentBackup.appLauncherLabel,
                    passwordPageIconEnabled =
                        pageAdjustmentBackup.passwordPageIconEnabled,
                    authenticatorPageIconEnabled =
                        pageAdjustmentBackup.authenticatorPageIconEnabled,
                    passkeyPageIconEnabled =
                        pageAdjustmentBackup.passkeyPageIconEnabled,
                    unmatchedIconHandlingStrategy =
                        pageAdjustmentBackup.unmatchedIconHandlingStrategy,
                    passwordFieldSettingsVersion =
                        pageAdjustmentBackup.passwordFieldSettingsVersion,
                    passwordContentEditorEnabled = pageAdjustmentBackup.passwordContentEditorEnabled,
                    separateUsernameAccountEnabled =
                        pageAdjustmentBackup.separateUsernameAccountEnabled,
                    presetCustomFieldsJson =
                        pageAdjustmentBackup.presetCustomFieldsJson,
                    passwordFieldVisibility =
                        PageAdjustmentPasswordFieldVisibilitySnapshot(
                            securityVerification =
                                pageAdjustmentBackup.passwordFieldVisibility.securityVerification,
                            categoryAndNotes =
                                pageAdjustmentBackup.passwordFieldVisibility.categoryAndNotes,
                            appBinding =
                                pageAdjustmentBackup.passwordFieldVisibility.appBinding,
                            personalInfo =
                                pageAdjustmentBackup.passwordFieldVisibility.personalInfo,
                            addressInfo =
                                pageAdjustmentBackup.passwordFieldVisibility.addressInfo,
                            paymentInfo =
                                pageAdjustmentBackup.passwordFieldVisibility.paymentInfo,
                        ),
                )
            )
            warnings.add(strings.get(R.string.backup_report_restored, strings.get(R.string.legacy_ui_config_page_adjustment)))
        } catch (e: Exception) {
            android.util.Log.w("WebDavHelper", "Failed to restore page adjustment settings: ${e.javaClass.simpleName}")
            warnings.add(strings.get(R.string.backup_report_restore_failed, strings.get(R.string.legacy_ui_config_page_adjustment), e.message ?: strings.get(R.string.import_data_unknown_error)))
        }
    }

    private suspend fun restoreSecurityQuestionsEntry(
        tempFile: File,
        warnings: MutableList<String>,
    ) {
        try {
            val securityQuestionsBackup = Json { ignoreUnknownKeys = true }
                .decodeFromString<SecurityQuestionsBackupEntry>(
                    tempFile.readText(Charsets.UTF_8)
                )
            val restored = SecurityManager(context)
                .restoreSecurityQuestionsFromBackup(
                    SecurityQuestionsBackupSnapshot(
                        question1Id = securityQuestionsBackup.question1Id,
                        question1Text = securityQuestionsBackup.question1Text,
                        answer1Hash = securityQuestionsBackup.answer1Hash,
                        question2Id = securityQuestionsBackup.question2Id,
                        question2Text = securityQuestionsBackup.question2Text,
                        answer2Hash = securityQuestionsBackup.answer2Hash,
                    )
                )
            if (restored) {
                warnings.add(strings.get(R.string.backup_report_restored, strings.get(R.string.security_questions)))
            } else {
                warnings.add(strings.get(R.string.backup_security_questions_invalid))
            }
        } catch (e: Exception) {
            android.util.Log.w(
                "WebDavHelper",
                "Failed to restore security questions: ${e.javaClass.simpleName}"
            )
            warnings.add(strings.get(R.string.backup_report_restore_failed, strings.get(R.string.security_questions), e.message ?: strings.get(R.string.import_data_unknown_error)))
        }
    }

    private suspend fun restoreLegacyMonicaConfigEntry(
        tempFile: File,
        warnings: MutableList<String>,
        resolvedDecryptPassword: String?,
    ) {
        try {
            val monicaConfigJson = tempFile.readText(Charsets.UTF_8)
            val json = Json { ignoreUnknownKeys = true }
            val monicaConfigBackup = json.decodeFromString<MonicaConfigBackupEntry>(monicaConfigJson)

            val autofillBlockedFieldRecords = monicaConfigBackup.blockedFieldSignatures
                .mapNotNull { backup ->
                    backup.signatureKey
                        .trim()
                        .takeIf { it.isNotBlank() }
                        ?.let { signatureKey ->
                            AutofillPreferences.BlockedFieldSignatureRecord(
                                signatureKey = signatureKey,
                                packageName = backup.packageName?.trim()?.ifBlank { null },
                                webDomain = backup.webDomain?.trim()?.ifBlank { null },
                                hints = backup.hints,
                                blockedAt = backup.blockedAt,
                            )
                        }
                }
            if (autofillBlockedFieldRecords.isNotEmpty()) {
                AutofillPreferences(context).importBlockedFieldSignatureRecords(autofillBlockedFieldRecords)
                warnings.add(strings.get(R.string.backup_report_restored_count, strings.get(R.string.autofill_blocked_fields_title), autofillBlockedFieldRecords.size))
            }

            if (monicaConfigBackup.saveBlockedTargets.isNotEmpty()) {
                AutofillPreferences(context).importSaveBlockedTargets(
                    monicaConfigBackup.saveBlockedTargets,
                )
                warnings.add(strings.get(R.string.backup_report_restored_count, strings.get(R.string.autofill_save_blocked_targets_title), monicaConfigBackup.saveBlockedTargets.size))
            }

            if (monicaConfigBackup.autofillBlacklistEnabled != null ||
                monicaConfigBackup.autofillBlacklistPackages != null
            ) {
                val normalizedPackages = monicaConfigBackup.autofillBlacklistPackages
                    ?.mapNotNull { it.trim().takeIf { packageName -> packageName.isNotBlank() } }
                    ?.toSet()
                AutofillPreferences(context).apply {
                    monicaConfigBackup.autofillBlacklistEnabled?.let {
                        setBlacklistEnabled(it)
                    }
                    normalizedPackages?.let {
                        setBlacklistPackages(it)
                    }
                }
                if (normalizedPackages != null) {
                    warnings.add(strings.get(R.string.backup_report_restored_count, strings.get(R.string.autofill_blacklist_title), normalizedPackages.size))
                }
            }

            val restoredBitwardenVaultCount = restoreBitwardenVaultBackups(
                monicaConfigBackup.bitwardenVaults,
                resolvedDecryptPassword,
                warnings,
            )
            if (restoredBitwardenVaultCount > 0) {
                warnings.add(strings.get(R.string.backup_bitwarden_restored_locked, restoredBitwardenVaultCount))
            }

            if (!isConfigured()) {
                if (monicaConfigBackup.encryptedPassword.isBlank()) {
                    warnings.add(strings.get(R.string.backup_webdav_password_missing))
                } else {
                    try {
                        val decryptedWebDavPassword = decryptBackupValueWithLegacyFallback(
                            monicaConfigBackup.encryptedPassword,
                            resolvedDecryptPassword,
                        ).orEmpty()

                        val decryptedEncPassword = decryptBackupValueWithLegacyFallback(
                            monicaConfigBackup.encryptedEncryptionPassword,
                            resolvedDecryptPassword,
                        ).orEmpty()

                        if (monicaConfigBackup.serverUrl.isNotEmpty() &&
                            monicaConfigBackup.username.isNotEmpty() &&
                            decryptedWebDavPassword.isNotEmpty()
                        ) {
                            configure(monicaConfigBackup.serverUrl, monicaConfigBackup.username, decryptedWebDavPassword)
                            if (monicaConfigBackup.enableEncryption && decryptedEncPassword.isNotEmpty()) {
                                configureEncryption(true, decryptedEncPassword)
                            }
                            configureAutoBackup(monicaConfigBackup.autoBackupEnabled)
                            android.util.Log.d("WebDavHelper", "Restored WebDAV config from legacy Monica config")
                            warnings.add(strings.get(R.string.backup_webdav_config_restored, monicaConfigBackup.serverUrl))
                        }
                    } catch (e: Exception) {
                        android.util.Log.w("WebDavHelper", "Failed to decrypt legacy Monica config WebDAV credentials: ${e.javaClass.simpleName}")
                        warnings.add(strings.get(R.string.backup_webdav_config_decrypt_failed, e.message ?: strings.get(R.string.import_data_unknown_error)))
                    }
                }
            } else {
                android.util.Log.d("WebDavHelper", "WebDAV already configured, skipping legacy Monica connection restore")
                warnings.add(strings.get(R.string.backup_webdav_config_skipped))
            }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) {
            android.util.Log.w("WebDavHelper", "Failed to restore legacy Monica configuration")
            warnings.add(strings.get(R.string.backup_report_restore_failed, strings.get(R.string.backup_component_settings), strings.get(R.string.import_data_unknown_error)))
        }
    }

    private suspend fun restoreWebDavConnectionEntry(
        tempFile: File,
        warnings: MutableList<String>,
        resolvedDecryptPassword: String?,
    ) {
        try {
            val webDavConfigJson = tempFile.readText(Charsets.UTF_8)
            val json = Json { ignoreUnknownKeys = true }
            val webDavConfigBackup = json.decodeFromString<WebDavConnectionBackupEntry>(webDavConfigJson)

            // 只有当本地未配置 WebDAV 时才恢复连接信息
            if (!isConfigured()) {
                if (webDavConfigBackup.encryptedPassword.isBlank()) {
                    warnings.add(strings.get(R.string.backup_webdav_password_missing))
                } else {
                    try {
                        val decryptedWebDavPassword = decryptBackupValueWithLegacyFallback(
                            webDavConfigBackup.encryptedPassword,
                            resolvedDecryptPassword,
                        ).orEmpty()

                        val decryptedEncPassword = decryptBackupValueWithLegacyFallback(
                            webDavConfigBackup.encryptedEncryptionPassword,
                            resolvedDecryptPassword,
                        ).orEmpty()

                        if (webDavConfigBackup.serverUrl.isNotEmpty() &&
                            webDavConfigBackup.username.isNotEmpty() &&
                            decryptedWebDavPassword.isNotEmpty()) {

                            // 配置 WebDAV 连接；旧备份没有目录字段时维持原行为。
                            configure(
                                webDavConfigBackup.serverUrl,
                                webDavConfigBackup.username,
                                decryptedWebDavPassword,
                                useSubfolder = webDavConfigBackup.backupSubfolder ?: true,
                                folderName = webDavConfigBackup.backupSubfolderName
                                    ?: takagi.ru.monica.webdav.WebDavUrlBuilder.DEFAULT_BACKUP_FOLDER,
                            )

                            // 配置加密设置
                            if (webDavConfigBackup.enableEncryption && decryptedEncPassword.isNotEmpty()) {
                                configureEncryption(true, decryptedEncPassword)
                            }

                            // 配置自动备份
                            configureAutoBackup(webDavConfigBackup.autoBackupEnabled)
                            webDavConfigBackup.backupRetentionConfig?.let(::setBackupRetentionConfig)

                            android.util.Log.d("WebDavHelper", "Restored WebDAV config")
                            warnings.add(strings.get(R.string.backup_webdav_config_restored, webDavConfigBackup.serverUrl))
                        }
                    } catch (e: Exception) {
                        android.util.Log.w("WebDavHelper", "Failed to decrypt WebDAV credentials: ${e.javaClass.simpleName}")
                        warnings.add(strings.get(R.string.backup_webdav_config_decrypt_failed, e.message ?: strings.get(R.string.import_data_unknown_error)))
                    }
                }
            } else {
                android.util.Log.d("WebDavHelper", "WebDAV already configured, skipping restore")
                warnings.add(strings.get(R.string.backup_webdav_config_skipped))
            }
        } catch (e: Exception) {
            android.util.Log.w("WebDavHelper", "Failed to restore WebDAV config: ${e.javaClass.simpleName}")
            warnings.add(strings.get(R.string.backup_report_restore_failed, "WebDAV", e.message ?: strings.get(R.string.import_data_unknown_error)))
        }
    }

    /**
     * 下载并恢复备份 - 返回密码、其他数据和恢复报告
     * @param backupFile 要恢复的备份文件信息
     * @param decryptPassword 解密密码 (如果文件已加密)
     */
    suspend fun downloadAndRestoreBackup(
        backupFile: BackupFile,
        decryptPassword: String? = null,
        overwrite: Boolean = false,
        restoreMonicaConfig: Boolean? = true,
    ): Result<RestoreResult> = BackupTemporaryFiles.deliverOnIo(
        discard = { result -> result.getOrNull()?.content?.portableAttachments?.close() },
    ) {
        var temporary: BackupTemporaryFiles.Workspace? = null
        var parsed: RestoreResult? = null
        var handedOff = false
        try {
            // 1. 下载备份文件
            val workspace = BackupTemporaryFiles.create(context.cacheDir).also { temporary = it }
            val downloadedFile = workspace.file("download.zip")
            val downloadResult = downloadBackup(backupFile, downloadedFile)
            
            if (downloadResult.isFailure) {
                return@deliverOnIo Result.failure(downloadResult.exceptionOrNull()
                    ?: Exception(strings.get(R.string.backup_download_failed)))
            }
            
            try {
                // 2. 调用的恢复方法
                val restoreResult = restoreFromBackupFile(
                    backupFile = downloadedFile,
                    decryptPassword = decryptPassword,
                    overwrite = overwrite,
                    restoreMonicaConfig = restoreMonicaConfig,
                )
                if (restoreResult.isFailure) {
                    // 如果是密码错误，传递具体的异常
                    val ex = restoreResult.exceptionOrNull()
                    if (ex is PasswordRequiredException || ex is MonicaConfigDecisionRequiredException) {
                        return@deliverOnIo Result.failure(ex)
                    }
                    return@deliverOnIo Result.failure(ex ?: Exception(strings.get(R.string.legacy_ui_report_restore_failed)))
                }
                
                val result = restoreResult.getOrThrow().also { parsed = it }
                Result.success(result).also { handedOff = true }
            } finally {
                // 清理下载的文件
                downloadedFile.delete()
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Result.failure(Exception(strings.get(R.string.webdav_restore_failed, e.message ?: strings.get(R.string.import_data_unknown_error))))
        } finally {
            try { if (!handedOff) parsed?.content?.portableAttachments?.close() }
            finally {
                try { temporary?.close() }
                catch (error: Throwable) { parsed?.content?.portableAttachments?.close(); throw error }
            }
        }
    }
    
    internal data class ImportedPasswords(
        val passwords: List<PasswordEntry>,
        val customFields: Map<Long, List<CustomFieldBackupEntry>>,
    )

    internal fun importPasswordsFromCSV(file: File): ImportedPasswords {
        val passwords = mutableListOf<PasswordEntry>()
        val fields = mutableMapOf<Long, List<CustomFieldBackupEntry>>()
        val ids = mutableSetOf<Long>()
        readPasswordCsv(file) { row, custom ->
            // CSV rows without source IDs must stay distinct until Room has assigned real IDs.
            val entry = if (row.id == 0L) row.copy(id = -1L - passwords.size) else row
            require(ids.add(entry.id))
            passwords.add(entry)
            if (custom.isNotEmpty()) fields[entry.id] = custom
        }
        return ImportedPasswords(passwords, fields)
    }

    private fun readPasswordCsv(
        file: File,
        compareWith: RestoreParsedEntries? = null,
        accept: ((PasswordEntry, List<CustomFieldBackupEntry>) -> Unit)? = null,
    ): Int {
        var count = 0
        CsvRecordStream(CsvRecords.utf8Reader(file.inputStream())).use { reader ->
            val first = generateSequence { reader.read() }.first { it.isNotBlank() }.removePrefix("\uFEFF")
            val fields = CsvRecords.fields(first, allowQuotePadding = true)
            val format = detectPasswordCsvFormat(fields)
            val header = fields.map { it.trim().lowercase(Locale.ROOT) }
            val chromeColumns = listOf("name", "url", "username", "password", "note", "email", "phone", "custom_fields")
            if (format == PasswordCsvFormat.UNKNOWN) {
                // A damaged or reordered header must not become the first credential.
                val labels = chromeColumns + listOf("title", "website", "notes", "type", "data", "id")
                require(header.distinct().count { it in labels } < 2)
            } else {
                require(header.distinct().size == header.size)
                // The two older decoders use positions, not a column lookup.
                when (format) {
                    PasswordCsvFormat.APP_EXPORT -> require(header.take(4) == listOf("id", "type", "title", "data"))
                    PasswordCsvFormat.LEGACY -> require(header.indexOf("title") == 1 &&
                        header.indexOf("username") == 3 && header.indexOf("password") == 4)
                    else -> Unit
                }
            }
            val indexes = if (format == PasswordCsvFormat.CHROME) {
                require("note" !in header || "notes" !in header)
                chromeColumns.map { column ->
                    header.indexOf(if (column == "note" && "notes" in header) "notes" else column)
                }
            } else null
            val customIndex = when (format) {
                PasswordCsvFormat.UNKNOWN -> if (fields.size == 8) 7 else -1
                else -> header.indexOf("custom_fields")
            }

            // Consume a multiset, since ZIP order is independent of CSV order and identical
            // logins may have different field owners. Older exports have no custom field column.
            data class CopyKey(
                val name: String, val url: String, val username: String, val password: String,
                val notes: String?, val email: String?, val phone: String?,
                val custom: List<CustomFieldBackupEntry>?,
            )
            fun key(entry: PasswordEntry, custom: List<CustomFieldBackupEntry>) = CopyKey(
                entry.title.ifBlank { entry.website.ifBlank { entry.username } }.trim(),
                entry.website.trim(), entry.username, entry.password,
                entry.notes.takeIf { "note" in header || "notes" in header },
                entry.email.trim().takeIf { "email" in header },
                entry.phone.trim().takeIf { "phone" in header },
                custom.takeIf { customIndex >= 0 },
            )
            val remaining = compareWith?.let { entries ->
                entries.passwordsWithMetadata.asSequence().map { it.first }.filterNot { it.isDeleted }
                    .groupingBy { key(it, entries.pendingCustomFields[it.id].orEmpty()) }
                    .eachCountTo(mutableMapOf())
            }

            fun parse(row: List<String>) {
                require(row.size == fields.size)
                if (format == PasswordCsvFormat.APP_EXPORT && row[1] != "PASSWORD") {
                    require(row.size >= 9 && ItemType.entries.any { it.name == row[1] })
                    return
                }
                val normalized = indexes?.map { row.getOrNull(it).orEmpty() } ?: row
                val entry = requireNotNull(parsePasswordEntry(normalized, format))
                val value = row.getOrNull(customIndex).orEmpty()
                val custom = if (value.isEmpty()) emptyList()
                    else Json.decodeFromString<List<CustomFieldBackupEntry>>(value)
                require(entry.hasBackupContent() || custom.isNotEmpty())
                if (remaining != null) {
                    val copy = key(entry, custom)
                    val left = requireNotNull(remaining[copy])
                    if (left == 1) remaining.remove(copy) else remaining[copy] = left - 1
                }
                accept?.invoke(entry, custom)
                count++
            }

            if (format == PasswordCsvFormat.UNKNOWN) parse(fields)
            while (true) {
                val record = reader.read() ?: break
                if (record.isNotBlank()) parse(CsvRecords.fields(record, allowQuotePadding = true))
            }
            require(remaining.isNullOrEmpty())
        }
        require(count > 0)
        return count
    }

    // The serializer omits defaults. A passwordless login is valid, but an empty
    // object, an ID alone or a row of delimiters must not authorize replacement.
    private fun PasswordEntry.hasBackupContent() =
        title.isNotBlank() || username.isNotEmpty() || password.isNotEmpty() ||
            website.isNotBlank() || email.isNotBlank() || phone.isNotBlank() || notes.isNotEmpty() ||
            passkeyBindings.isNotEmpty() || ssoProvider.isNotEmpty() || wifiMetadata.isNotEmpty() ||
            sshKeyData.isNotEmpty() || authenticatorKey.isNotEmpty() || appPackageName.isNotBlank() ||
            boundNoteId != null || creditCardNumber.isNotEmpty() || addressLine.isNotBlank()

    private fun restorePasswordFromJson(
        file: File,
        entries: RestoreParsedEntries,
    ): Pair<PasswordEntry, String?>? {
        return try {
            val content = CsvRecords.utf8Reader(file.inputStream()).use { it.readText() }
            val backup = Json { ignoreUnknownKeys = true }.decodeFromString<PasswordBackupEntry>(content)
            val entry = restorePasswordAsMonicaLocal(backup)
            require(entry.hasBackupContent() || backup.customFields.isNotEmpty())
            require(entries.passwordIds.add(backup.id))
            if (backup.customFields.isNotEmpty()) entries.pendingCustomFields[backup.id] = backup.customFields
            entry to backup.categoryName
        } catch (e: Exception) {
            android.util.Log.w("WebDavHelper", "Failed to parse password JSON: ${e.javaClass.simpleName}")
            null
        }
    }

    private fun normalizePasswordHistoryForBackup(
        entry: PasswordHistoryEntry,
        securityManager: SecurityManager
    ): PasswordHistoryBackupEntry {
        val decoded = decodePasswordHistoryForBackup(entry.password, securityManager)
            ?: throw PortableSecretExportException(
                entryTitle = strings.get(R.string.backup_password_history_entry, entry.entryId),
                cause = IllegalStateException("Stored password history cannot be decrypted")
            )
        return PasswordHistoryBackupEntry(
            entryId = entry.entryId,
            password = decoded,
            lastUsedAt = entry.lastUsedAt.time
        )
    }

    private fun decodePasswordHistoryForBackup(
        value: String,
        securityManager: SecurityManager
    ): String? {
        if (value.isEmpty()) return ""

        var current = value
        var changed = false
        repeat(3) {
            val decrypted = runCatching { securityManager.decryptData(current) }.getOrNull() ?: return@repeat
            if (decrypted == current) {
                return current
            }
            current = decrypted
            changed = true
        }
        if (changed) {
            return current
        }

        return if (looksLikeEncryptedHistoryPayload(value)) {
            null
        } else {
            value
        }
    }

    private fun looksLikeEncryptedHistoryPayload(value: String): Boolean {
        val trimmed = value.trim()
        if (
            trimmed.startsWith("MDK|") ||
            trimmed.startsWith("V2|") ||
            trimmed.startsWith("C2|")
        ) {
            return true
        }
        return runCatching {
            val decoded = android.util.Base64.decode(trimmed, android.util.Base64.DEFAULT)
            decoded.size >= 28
        }.getOrDefault(false)
    }

    private fun restoreNoteFromJson(
        file: File,
        noteFolders: MutableMap<String, MutableSet<String?>>,
    ): Pair<DataExportImportManager.ExportItem, String?>? {
        return try {
            val json = Json { ignoreUnknownKeys = true }
            val text = file.readText(Charsets.UTF_8)
            val entry = json.parseToJsonElement(text).jsonObject
            fun stringField(name: String, defaultValue: String = ""): String {
                return entry[name]?.jsonPrimitive?.contentOrNull ?: defaultValue
            }
            fun longField(name: String, defaultValue: Long = 0L): Long {
                return entry[name]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: defaultValue
            }
            fun booleanField(name: String, defaultValue: Boolean = false): Boolean {
                return entry[name]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull() ?: defaultValue
            }
            val categoryName = entry["categoryName"]?.jsonPrimitive?.contentOrNull
            if (!categoryName.isNullOrBlank()) {
                val uuid = (entry["localFolderUuid"] as? JsonPrimitive)?.contentOrNull
                noteFolders.getOrPut(categoryName) { mutableSetOf() }.add(uuid)
            }
            Pair(
                restoreSecureItemAsMonicaLocal(
                    sourceId = longField("id"),
                    itemType = ItemType.NOTE,
                    title = stringField("title"),
                    itemData = stringField("itemData"),
                    notes = stringField("notes"),
                    isFavorite = booleanField("isFavorite"),
                    sortOrder = longField("sortOrder").toInt(),
                    imagePaths = stringField("imagePaths"),
                    createdAt = longField("createdAt", System.currentTimeMillis()),
                    updatedAt = longField("updatedAt", System.currentTimeMillis()),
                    isArchived = booleanField("isArchived"),
                    archivedAt = longField("archivedAt").takeIf { it > 0L },
                ),
                categoryName
            )
        } catch (e: Exception) {
            android.util.Log.w("WebDavHelper", "Failed to restore note: ${e.javaClass.simpleName}")
            null
        }
    }

    private fun restoreCardWalletItemFromJson(
        file: File,
        fallbackType: ItemType
    ): Pair<DataExportImportManager.ExportItem, String?>? {
        return try {
            val json = Json { ignoreUnknownKeys = true }
            val text = file.readText(Charsets.UTF_8)
            val entry = json.parseToJsonElement(text).jsonObject
            fun stringField(name: String, defaultValue: String = ""): String {
                return entry[name]?.jsonPrimitive?.contentOrNull ?: defaultValue
            }
            fun longField(name: String, defaultValue: Long = 0L): Long {
                return entry[name]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: defaultValue
            }
            fun booleanField(name: String, defaultValue: Boolean = false): Boolean {
                return entry[name]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull() ?: defaultValue
            }
            val itemType = SecureItemRestoreTypeResolver.resolve(
                rawType = stringField("itemType"),
                itemData = stringField("itemData"),
                sourceFileName = file.name
            ) ?: fallbackType
            Pair(
                restoreSecureItemAsMonicaLocal(
                    sourceId = longField("id"),
                    itemType = itemType,
                    title = stringField("title"),
                    itemData = stringField("itemData"),
                    notes = stringField("notes"),
                    isFavorite = booleanField("isFavorite"),
                    sortOrder = longField("sortOrder").toInt(),
                    imagePaths = stringField("imagePaths"),
                    createdAt = longField("createdAt", System.currentTimeMillis()),
                    updatedAt = longField("updatedAt", System.currentTimeMillis()),
                    isArchived = booleanField("isArchived"),
                    archivedAt = longField("archivedAt").takeIf { it > 0L },
                ),
                entry["categoryName"]?.jsonPrimitive?.contentOrNull
            )
        } catch (e: Exception) {
            android.util.Log.w("WebDavHelper", "Failed to restore card wallet item: ${e.javaClass.simpleName}")
            null
        }
    }

    private fun restoreTotpFromJson(file: File): Pair<DataExportImportManager.ExportItem, String?>? {
        return try {
            val json = Json { ignoreUnknownKeys = true }
            val text = file.readText(Charsets.UTF_8)
            val entry = json.parseToJsonElement(text).jsonObject
            fun stringField(name: String, defaultValue: String = ""): String {
                return entry[name]?.jsonPrimitive?.contentOrNull ?: defaultValue
            }
            fun longField(name: String, defaultValue: Long = 0L): Long {
                return entry[name]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: defaultValue
            }
            fun booleanField(name: String, defaultValue: Boolean = false): Boolean {
                return entry[name]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull() ?: defaultValue
            }
            Pair(
                restoreSecureItemAsMonicaLocal(
                    sourceId = longField("id"),
                    itemType = ItemType.TOTP,
                    title = stringField("title"),
                    itemData = normalizeRestoredTotpItemData(stringField("itemData"), stringField("title")),
                    notes = stringField("notes"),
                    isFavorite = booleanField("isFavorite"),
                    sortOrder = longField("sortOrder").toInt(),
                    imagePaths = stringField("imagePaths"),
                    createdAt = longField("createdAt", System.currentTimeMillis()),
                    updatedAt = longField("updatedAt", System.currentTimeMillis()),
                    isArchived = booleanField("isArchived"),
                    archivedAt = longField("archivedAt").takeIf { it > 0L },
                ),
                entry["categoryName"]?.jsonPrimitive?.contentOrNull
            )
        } catch (e: Exception) {
            android.util.Log.w("WebDavHelper", "Failed to restore totp: ${e.javaClass.simpleName}")
            null
        }
    }

    private fun normalizeRestoredTotpItem(
        item: DataExportImportManager.ExportItem
    ): DataExportImportManager.ExportItem {
        if (!item.itemType.equals(ItemType.TOTP.name, ignoreCase = true)) {
            return item
        }
        val normalizedItemData = normalizeRestoredTotpItemData(item.itemData, item.title)
        return if (normalizedItemData == item.itemData) {
            item
        } else {
            item.copy(itemData = normalizedItemData)
        }
    }

    /**
     * 兼容老备份中的 Steam 验证器：
     * - otpType 丢失/小写时，按 Steam 特征自动修正为 STEAM
     * - 强制 Steam 使用 5 位、30 秒、SHA1
     */
    private fun normalizeRestoredTotpItemData(itemData: String, title: String): String {
        val json = Json { ignoreUnknownKeys = true }
        val root = runCatching { json.parseToJsonElement(itemData).jsonObject }.getOrNull()
            ?: return itemData

        val normalizedMap = root.toMutableMap()
        var changed = false

        val rawOtpType = root["otpType"]?.jsonPrimitive?.contentOrNull
        val canonicalOtpType = when (rawOtpType?.trim()?.uppercase(Locale.ROOT)) {
            OtpType.TOTP.name -> OtpType.TOTP.name
            OtpType.HOTP.name -> OtpType.HOTP.name
            OtpType.STEAM.name -> OtpType.STEAM.name
            OtpType.YANDEX.name -> OtpType.YANDEX.name
            OtpType.MOTP.name -> OtpType.MOTP.name
            else -> null
        }
        if (canonicalOtpType != null && canonicalOtpType != rawOtpType) {
            normalizedMap["otpType"] = JsonPrimitive(canonicalOtpType)
            changed = true
        }

        val candidateJson = JsonObject(normalizedMap).toString()
        val totpData = TotpDataResolver.parseStoredItemData(
            itemData = candidateJson,
            fallbackIssuer = title
        )
            ?: return if (changed) candidateJson else itemData

        val hasSteamMetadata = listOf(
            totpData.steamFingerprint,
            totpData.steamDeviceId,
            totpData.steamSerialNumber,
            totpData.steamSharedSecretBase64,
            totpData.steamRevocationCode,
            totpData.steamIdentitySecret,
            totpData.steamTokenGid,
            totpData.steamRawJson
        ).any { it.isNotBlank() }
        val looksLikeSteam = listOf(totpData.issuer, totpData.accountName, title).any {
            it.contains("steam", ignoreCase = true)
        } || totpData.link.contains("encoder=steam", ignoreCase = true)

        val shouldForceSteam = totpData.otpType == OtpType.STEAM ||
            hasSteamMetadata ||
            (looksLikeSteam && totpData.otpType == OtpType.TOTP)

        fun updateField(key: String, value: JsonPrimitive) {
            if (normalizedMap[key] != value) {
                normalizedMap[key] = value
                changed = true
            }
        }

        if (shouldForceSteam) {
            updateField("otpType", JsonPrimitive(OtpType.STEAM.name))
            updateField("digits", JsonPrimitive(5))
            updateField("period", JsonPrimitive(30))
            updateField("algorithm", JsonPrimitive("SHA1"))
        }

        return if (changed) JsonObject(normalizedMap).toString() else itemData
    }

    private fun restorePasskeyFromJson(file: File): Pair<PasskeyEntry, String?>? {
        return try {
            val json = Json { ignoreUnknownKeys = true }
            val text = file.readText(Charsets.UTF_8)
            val backup = json.parseToJsonElement(text).jsonObject
            fun stringField(name: String, defaultValue: String = ""): String {
                return backup[name]?.jsonPrimitive?.contentOrNull ?: defaultValue
            }
            fun nullableStringField(name: String): String? {
                return backup[name]?.jsonPrimitive?.contentOrNull
            }
            fun intField(name: String, defaultValue: Int = 0): Int {
                return backup[name]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: defaultValue
            }
            fun longField(name: String, defaultValue: Long = 0L): Long {
                return backup[name]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: defaultValue
            }
            fun booleanField(name: String, defaultValue: Boolean = false): Boolean {
                return backup[name]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull() ?: defaultValue
            }
            val restoredPrivateKey = PasskeyBackupPortabilityPolicy.prepareRestore(
                storedPrivateKey = stringField("privateKeyAlias"),
                resolvePrivateKey = { stored -> PasskeyPrivateKeyStore.resolve(securityManager, stored) },
                normalizePrivateKey = PasskeyPrivateKeySupport::exportPkcs8Base64,
            )
            Pair(
                PasskeyEntry(
                    id = 0,
                    credentialId = stringField("credentialId"),
                    rpId = stringField("rpId"),
                    rpName = stringField("rpName"),
                    userId = stringField("userId"),
                    userName = stringField("userName"),
                    userDisplayName = stringField("userDisplayName"),
                    publicKeyAlgorithm = intField("publicKeyAlgorithm", -7),
                    publicKey = stringField("publicKey"),
                    privateKeyAlias = restoredPrivateKey.privateKeyMaterial,
                    createdAt = longField("createdAt", System.currentTimeMillis()),
                    lastUsedAt = longField("lastUsedAt", System.currentTimeMillis()),
                    useCount = intField("useCount"),
                    iconUrl = nullableStringField("iconUrl"),
                    isDiscoverable = booleanField("isDiscoverable", true),
                    isUserVerificationRequired = booleanField("isUserVerificationRequired", true),
                    transports = stringField("transports", "internal"),
                    aaguid = stringField("aaguid"),
                    signCount = longField("signCount"),
                    backupEligible = takagi.ru.monica.passkey.PasskeyBackupFlags.readBoolean(org.json.JSONObject(text), "backupEligible"),
                    backupState = takagi.ru.monica.passkey.PasskeyBackupFlags.readBoolean(org.json.JSONObject(text), "backupState"),
                    isBackedUp = true,
                    notes = stringField("notes"),
                    boundPasswordId = backup["boundPasswordId"]?.jsonPrimitive?.contentOrNull?.toLongOrNull(),
                    syncStatus = restoredPrivateKey.syncStatus,
                    passkeyMode = normalizePasskeyMode(nullableStringField("passkeyMode"))
                ),
                nullableStringField("categoryName")
            )
        } catch (e: Exception) {
            android.util.Log.w("WebDavHelper", "Failed to restore passkey: ${e.javaClass.simpleName}")
            null
        }
    }

    private fun normalizePasskeyMode(value: String?): String {
        return when (value) {
            PasskeyEntry.MODE_BW_COMPAT -> PasskeyEntry.MODE_BW_COMPAT
            PasskeyEntry.MODE_KEEPASS_COMPAT -> PasskeyEntry.MODE_KEEPASS_COMPAT
            else -> PasskeyEntry.MODE_LEGACY
        }
    }

    private fun detectPasswordCsvFormat(fields: List<String>): PasswordCsvFormat {
        val lowered = fields.map { it.trim().lowercase(Locale.ROOT) }
        return when {
            lowered.contains("type") && lowered.contains("data") && 
            lowered.contains("id") -> PasswordCsvFormat.APP_EXPORT
            lowered.contains("name") && lowered.contains("url") &&
                lowered.contains("username") && lowered.contains("password") -> PasswordCsvFormat.CHROME
            lowered.contains("title") && lowered.contains("password") -> PasswordCsvFormat.LEGACY
            else -> PasswordCsvFormat.UNKNOWN
        }
    }

    private fun parsePasswordEntry(fields: List<String>, format: PasswordCsvFormat): PasswordEntry? {
        return when (format) {
            PasswordCsvFormat.APP_EXPORT -> parseAppPasswordFields(fields)
            PasswordCsvFormat.CHROME -> parseChromePasswordFields(fields)
            PasswordCsvFormat.LEGACY -> parseLegacyPasswordFields(fields)
            PasswordCsvFormat.UNKNOWN -> when {
                fields.getOrNull(1) == "PASSWORD" && fields.size >= 9 -> parseAppPasswordFields(fields)
                fields.size >= 11 -> parseLegacyPasswordFields(fields)
                fields.size in 4..8 -> parseChromePasswordFields(fields)
                else -> null
            }
        }
    }

    private fun parseAppPasswordFields(fields: List<String>): PasswordEntry? {
        return try {
            // ID, Type, Title, Data, Notes, IsFavorite, ImagePaths, CreatedAt, UpdatedAt
            if (fields.size >= 9 && fields.getOrNull(1) == "PASSWORD") {
                val id = fields.getOrNull(0)?.toLongOrNull() ?: 0L
                val title = fields.getOrNull(2) ?: ""
                val dataStr = fields.getOrNull(3) ?: ""
                val notes = fields.getOrNull(4) ?: ""
                val isFavorite = fields.getOrNull(5)?.toBoolean() ?: false
                val createdAt = fields.getOrNull(7)?.toLongOrNull()?.let { Date(it) } ?: Date()
                val updatedAt = fields.getOrNull(8)?.toLongOrNull()?.let { Date(it) } ?: Date()
                val categoryId = fields.getOrNull(9)?.toLongOrNull()
                // Parse Data string (username:x;password:y;...)
                val dataMap = parsePasswordDataString(dataStr)
                require("password" in dataMap)
                
                PasswordEntry(
                    id = id, // Preserve ID!
                    title = title,
                    username = dataMap["username"] ?: "",
                    password = dataMap["password"] ?: "",
                    website = dataMap["website"] ?: "",
                    email = dataMap["email"] ?: "",
                    phone = dataMap["phone"] ?: "",
                    notes = notes,
                    isFavorite = isFavorite,
                    createdAt = createdAt,
                    updatedAt = updatedAt,
                    categoryId = categoryId,
                    keepassDatabaseId = null,
                    keepassGroupPath = null,
                    keepassEntryUuid = null,
                    keepassGroupUuid = null,
                    bitwardenVaultId = null,
                    bitwardenCipherId = null,
                    bitwardenFolderId = null,
                    bitwardenRevisionDate = null,
                    bitwardenLocalModified = false
                )
            } else {
                null
            }
        } catch (e: Exception) {
            android.util.Log.e("WebDavHelper", "Failed to parse APP_EXPORT password CSV line: ${e.javaClass.simpleName}")
            null
        }
    }

    private fun parsePasswordDataString(data: String): Map<String, String> =
        takagi.ru.monica.util.CsvPasswordData.decode(data)

    private fun parseLegacyPasswordFields(fields: List<String>): PasswordEntry? {
        return try {
            if (fields.size >= 11) {
                PasswordEntry(
                    id = 0,
                    title = fields[1],
                    website = fields[2],
                    username = fields[3],
                    password = fields[4],
                    notes = fields[5],
                    isFavorite = fields[6].toBoolean(),
                    createdAt = Date(fields[7].toLong()),
                    updatedAt = Date(fields[8].toLong()),
                    sortOrder = fields.getOrNull(9)?.toIntOrNull() ?: 0,
                    isGroupCover = fields.getOrNull(10)?.toBoolean() ?: false
                )
            } else {
                null
            }
        } catch (e: Exception) {
            android.util.Log.e("WebDavHelper", "Failed to parse legacy password CSV line: ${e.javaClass.simpleName}")
            null
        }
    }

    private fun parseChromePasswordFields(fields: List<String>): PasswordEntry? {
        return try {
            if (fields.size >= 4) {
                val now = Date()
                val title = fields.getOrNull(0)?.trim().orEmpty()
                val website = fields.getOrNull(1)?.trim().orEmpty()
                val username = fields[2]
                val password = fields[3]
                val rawNote = fields.getOrNull(4) ?: ""
                val (note, metadata) = extractNoteAndMetadata(rawNote)
                val createdAt = metadata["createdAt"]?.toLongOrNull()?.let(::Date) ?: now
                val updatedAt = metadata["updatedAt"]?.toLongOrNull()?.let(::Date) ?: createdAt
                val email = fields.getOrNull(5)?.trim().orEmpty()
                val phone = fields.getOrNull(6)?.trim().orEmpty()

                PasswordEntry(
                    id = 0,
                    title = if (title.isNotBlank()) title else website.ifBlank { username },
                    website = website,
                    username = username,
                    password = password,
                    notes = note,
                    email = email,
                    phone = phone,
                    isFavorite = metadata["isFavorite"]?.toBoolean() ?: false,
                    createdAt = createdAt,
                    updatedAt = updatedAt,
                    sortOrder = metadata["sortOrder"]?.toIntOrNull() ?: 0,
                    isGroupCover = metadata["isGroupCover"]?.toBoolean() ?: false
                )
            } else {
                null
            }
        } catch (e: Exception) {
            android.util.Log.e("WebDavHelper", "Failed to parse Chrome password CSV line: ${e.javaClass.simpleName}")
            null
        }
    }

    private fun buildPasswordNoteWithMetadata(entry: PasswordEntry): String {
        val metaParts = listOf(
            "isFavorite=${entry.isFavorite}",
            "createdAt=${entry.createdAt.time}",
            "updatedAt=${entry.updatedAt.time}",
            "sortOrder=${entry.sortOrder}",
            "isGroupCover=${entry.isGroupCover}"
        )
        return buildString {
            if (entry.notes.isNotEmpty()) {
                append(entry.notes)
                append("\n\n")
            }
            append(PASSWORD_META_MARKER)
            append(metaParts.joinToString("|"))
        }
    }

    private fun extractNoteAndMetadata(noteRaw: String): Pair<String, Map<String, String>> {
        val markerIndex = noteRaw.lastIndexOf(PASSWORD_META_MARKER)
        if (markerIndex < 0) {
            return noteRaw to emptyMap()
        }
        val prefix = noteRaw.substring(0, markerIndex)
        val baseNote = when {
            prefix.isEmpty() -> ""
            prefix.endsWith("\r\n\r\n") -> prefix.dropLast(4)
            prefix.endsWith("\n\n") -> prefix.dropLast(2)
            else -> return noteRaw to emptyMap()
        }
        val parts = noteRaw.substring(markerIndex + PASSWORD_META_MARKER.length).split('|')
        val keys = listOf("isFavorite", "createdAt", "updatedAt", "sortOrder", "isGroupCover")
        if (parts.size != keys.size || parts.indices.any { !parts[it].startsWith(keys[it] + "=") }) {
            return noteRaw to emptyMap()
        }
        val values = parts.map { it.substringAfter('=') }
        if (values[0].toBooleanStrictOrNull() == null || values[1].toLongOrNull() == null ||
            values[2].toLongOrNull() == null || values[3].toIntOrNull() == null ||
            values[4].toBooleanStrictOrNull() == null
        ) return noteRaw to emptyMap()
        return baseNote to keys.zip(values).toMap()
    }

    private fun normalizeBackupIconValue(iconType: String, iconValue: String?): String? {
        if (iconValue.isNullOrBlank()) return iconValue
        return if (iconType.equals("UPLOADED", ignoreCase = true)) {
            File(iconValue).name
        } else {
            iconValue
        }
    }

    private enum class PasswordCsvFormat {
        APP_EXPORT,
        LEGACY,
        CHROME,
        UNKNOWN
    }

    private suspend fun restoreStagedKeePassDatabases(
        metadataById: Map<Long, KeePassDatabaseBackupEntry>,
        keyFilesById: Map<Long, ByteArray>,
        databaseFilesById: Map<Long, File>,
        invalidIds: Set<Long>,
        backupEncrypted: Boolean,
        warnings: MutableList<String>,
    ) {
        val ids = (metadataById.keys + keyFilesById.keys + databaseFilesById.keys).toSortedSet()
        if (ids.isEmpty()) return

        val database = try {
            takagi.ru.monica.data.PasswordDatabase.getDatabase(context)
        } catch (e: Exception) {
            warnings.add(strings.get(R.string.backup_keepass_local_open_failed))
            return
        }
        val keepassDao = database.localKeePassDatabaseDao()
        val keyFileStore = KeePassKeyFileStore(context)

        ids.forEach { dbId ->
            val stagedDatabaseFile = databaseFilesById[dbId]
            val metadata = metadataById[dbId]
            val validation = if (dbId in invalidIds) {
                KeePassBackupEntryPolicy.RestoreSetValidation(
                    canRestore = false,
                    warning = strings.get(R.string.backup_keepass_invalid_entries, dbId),
                )
            } else {
                KeePassBackupEntryPolicy.validateRestoreSet(
                    strings = strings,
                    databaseId = dbId,
                    hasMetadata = metadata != null,
                    hasDatabase = stagedDatabaseFile?.isFile == true,
                    declaredKeyEntryName = metadata?.keyFileEntryName,
                    hasKeyFile = keyFilesById.containsKey(dbId),
                    backupEncrypted = backupEncrypted,
                )
            }

            validation.warning?.let { warnings.add(strings.get(R.string.backup_keepass_validation, dbId, it)) }
            if (!validation.canRestore || metadata == null || stagedDatabaseFile == null) return@forEach

            var internalDatabaseFile: File? = null
            var storedKeyFile: KeePassKeyFileStore.StoredKeyFile? = null
            var keyFileWasReferenced = false
            try {
                if (validation.useKeyFile) {
                    val keyBytes = keyFilesById[dbId]
                        ?: error(strings.get(R.string.backup_keepass_key_missing))
                    val actualFingerprint = KeePassKeyFileStore.fingerprint(keyBytes)
                    if (
                        !metadata.keyFileFingerprint.isNullOrBlank() &&
                        !actualFingerprint.equals(metadata.keyFileFingerprint, ignoreCase = true)
                    ) {
                        throw SecurityException(strings.get(R.string.backup_keepass_key_mismatch))
                    }
                    val relativePath = KeePassKeyFileStore.relativePathForFingerprint(actualFingerprint, strings = strings)
                    keyFileWasReferenced = keepassDao.getAllDatabasesSync().any {
                        it.keyFileInternalPath == relativePath
                    }
                    storedKeyFile = keyFileStore.copyBytes(keyBytes, metadata.keyFileName)
                }

                val safeName = metadata.name
                    .replace(Regex("[^a-zA-Z0-9_-]"), "_")
                    .ifBlank { "database" }
                    .take(80)
                val internalFileName = "keepass_${System.currentTimeMillis()}_${safeName}_${dbId}.kdbx"
                val databaseFile = File(context.filesDir, "keepass/$internalFileName")
                internalDatabaseFile = databaseFile
                databaseFile.parentFile?.mkdirs()
                stagedDatabaseFile.copyTo(databaseFile, overwrite = false)

                val existingDbs = keepassDao.getAllDatabasesSync()
                val existsWithSameName = existingDbs.any { it.name == metadata.name }
                val newKeePassDb = takagi.ru.monica.data.LocalKeePassDatabase(
                    name = if (existsWithSameName) strings.get(R.string.backup_restored_name, metadata.name) else metadata.name,
                    description = metadata.description,
                    filePath = "keepass/$internalFileName",
                    // 恢复后的设备路径不能沿用旧设备 URI；只绑定当前设备内部副本。
                    keyFileUri = null,
                    keyFileInternalPath = storedKeyFile?.relativePath,
                    keyFileName = storedKeyFile?.fileName,
                    keyFileFingerprint = storedKeyFile?.fingerprint,
                    storageLocation = takagi.ru.monica.data.KeePassStorageLocation.INTERNAL,
                    isDefault = false,
                    createdAt = System.currentTimeMillis(),
                    lastAccessedAt = System.currentTimeMillis(),
                )
                keepassDao.insertDatabase(newKeePassDb)
                warnings.add(strings.get(R.string.backup_keepass_restored, metadata.name))
            } catch (e: Exception) {
                internalDatabaseFile?.delete()
                val failedKeyFile = storedKeyFile
                if (failedKeyFile != null && !keyFileWasReferenced) {
                    val referencedAfterFailure = runCatching {
                        keepassDao.getAllDatabasesSync().any {
                            it.keyFileInternalPath == failedKeyFile.relativePath
                        }
                    }.getOrDefault(true)
                    if (!referencedAfterFailure) {
                        runCatching { keyFileStore.deleteInternal(failedKeyFile.relativePath) }
                    }
                }
                android.util.Log.w("WebDavHelper", "Failed to restore KeePass database $dbId: ${e.javaClass.simpleName}")
                warnings.add(strings.get(R.string.backup_keepass_restore_failed, metadata.name))
            }
        }
    }

    private fun addFileToZip(zipOut: ZipOutputStream, file: File, entryName: String) {
        if (!file.exists()) return
        FileInputStream(file).use { fileIn ->
            val zipEntry = ZipEntry(entryName)
            zipOut.putNextEntry(zipEntry)
            fileIn.copyTo(zipOut)
            zipOut.closeEntry()
        }
    }

    private fun addBytesToZip(zipOut: ZipOutputStream, bytes: ByteArray, entryName: String) {
        val zipEntry = ZipEntry(entryName)
        zipOut.putNextEntry(zipEntry)
        try {
            zipOut.write(bytes)
        } finally {
            zipOut.closeEntry()
        }
    }

    private fun addDirectoryToZip(zipOut: ZipOutputStream, directory: File, basePath: String) {
        directory.walkTopDown()
            .filter { it.isFile }
            .forEach { file ->
                val relativePath = file.relativeTo(directory).invariantSeparatorsPath
                addFileToZip(zipOut, file, "$basePath/$relativePath")
            }
    }

    private fun toFolderKey(categoryName: String?): String {
        val normalized = categoryName?.trim().orEmpty()
        if (normalized.isEmpty()) return "_root"
        return buildString {
            normalized.forEach { ch ->
                append(
                    when {
                        ch.isLetterOrDigit() -> ch
                        ch == '-' || ch == '_' -> ch
                        ch.isWhitespace() -> '_'
                        else -> '_'
                    }
                )
            }
        }.trim('_').ifEmpty { "_root" }
    }

    private fun normalizeServerUrl(url: String): String {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return ""
        val withScheme = if (trimmed.contains("://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
        // A trailing slash is significant for WebDAV collections behind reverse proxies.
        return if (withScheme.endsWith('/')) withScheme.trimEnd('/') + "/" else withScheme
    }

    private fun buildConnectionCandidates(rawUrl: String): List<String> {
        val normalized = normalizeServerUrl(rawUrl)
        if (normalized.isBlank()) return emptyList()
        val candidates = mutableListOf(normalized)
        val path = runCatching { Uri.parse(normalized).path }.getOrNull().orEmpty()
        if (path.isBlank() || path == "/") {
            val davUrl = joinWebDavUrl(normalized, "dav")
            if (!candidates.contains(davUrl)) {
                candidates.add(davUrl)
            }
        }
        return candidates
    }

    private fun backupTransport() = takagi.ru.monica.webdav.WebDavBackupTransport(
        takagi.ru.monica.webdav.WebDavGateway.buildHttpClient(
            takagi.ru.monica.webdav.WebDavCredentials(username, password), serverUrl))

    private fun createSardineClient(
        serverUrl: String = this.serverUrl,
        username: String = this.username,
        password: String = this.password,
    ): Sardine {
        // 通过统一的 Gateway 构造，确保所有请求都经过预置式 Basic 鉴权、
        // 速率限制与 User-Agent 拦截器链（与 Kazumi webdav_client 一致）。
        return takagi.ru.monica.webdav.WebDavGateway.buildClient(
            takagi.ru.monica.webdav.WebDavCredentials(username, password),
            serverUrl
        )
    }

    private fun getBackupDirectoryPath(): String {
        return takagi.ru.monica.webdav.WebDavUrlBuilder.backupDirectory(
            serverUrl,
            backupSubfolderEnabled,
            backupSubfolderName,
        )
    }

    private fun collectionUrl(directory: String): String =
        if (serverUrl.endsWith('/')) directory.trimEnd('/') + "/" else directory

    private fun getBackupFilePath(fileName: String): String {
        return "${getBackupDirectoryPath()}/$fileName"
    }

    private fun joinWebDavUrl(baseUrl: String, childPath: String): String {
        val normalizedBase = normalizeServerUrl(baseUrl).trimEnd('/')
        val normalizedChild = childPath
            .trim()
            .replace('\\', '/')
            .trim('/')
        return if (normalizedChild.isBlank()) normalizedBase else "$normalizedBase/$normalizedChild"
    }

    private fun webDavPathExists(url: String): Boolean {
        val client = sardine ?: throw IllegalStateException("WebDAV not configured")
        // Only a confirmed 404 means the directory is absent. An uncertain read
        // must stop uploadBackup before it sends MKCOL or PUT.
        try {
            return client.exists(collectionUrl(url))
        } catch (e: Exception) {
            val classified = takagi.ru.monica.webdav.WebDavErrorClassifier.classify(e)
            when (classified.kind) {
                takagi.ru.monica.webdav.WebDavErrorKind.NotFound -> {
                    android.util.Log.d("WebDavHelper", "exists() -> not found: $url")
                    return false
                }
                takagi.ru.monica.webdav.WebDavErrorKind.RateLimited,
                takagi.ru.monica.webdav.WebDavErrorKind.AuthFailed,
                takagi.ru.monica.webdav.WebDavErrorKind.PermissionDenied -> {
                    android.util.Log.w(
                        "WebDavHelper",
                        "exists() failed for $url with kind=${classified.kind}"
                    )
                    throw e
                }
                else -> {
                    android.util.Log.w(
                        "WebDavHelper",
                        "exists() failed for $url with kind=${classified.kind}"
                    )
                    throw e
                }
            }
        }
    }
    
    /**
     * 上传备份文件
     * 使用流式上传避免内存溢出
     */
    suspend fun uploadBackup(file: File, isPermanent: Boolean = false, isPartial: Boolean = false,
        progress: TransferProgressReporter = TransferProgressReporter.None): Result<String> = withContext(Dispatchers.IO) {
        try {
            if (sardine == null) {
                return@withContext Result.failure(Exception("WebDAV not configured"))
            }
            
            // 检查文件大小，如果文件过大（>50MB），给出警告日志
            val fileSizeMB = file.length() / (1024 * 1024)
            if (fileSizeMB > 50) {
                android.util.Log.w("WebDavHelper", "Large backup file detected: ${fileSizeMB}MB. Consider compressing images first.")
            }
            
            // 子目录开启时按需创建；关闭时地址必须已经存在，不在用户地址上新建目录。
            val backupDir = getBackupDirectoryPath()
            if (!webDavPathExists(backupDir)) {
                if (!backupSubfolderEnabled) {
                    return@withContext Result.failure(
                        Exception(strings.get(R.string.webdav_backup_address_missing, backupDir))
                    )
                }
                sardine!!.createDirectory(backupDir)
            }
            
            // 生成带时间戳的文件名，保留加密标识
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val suffix = (if (isPartial) "_partial_${java.util.UUID.randomUUID()}" else "") +
                (if (isPermanent || isPartial) PERMANENT_SUFFIX else "")
            // 根据源文件名判断是否加密，保留 .enc.zip 后缀
            val isEncrypted = file.name.endsWith(".enc.zip")
            val fileName = if (isEncrypted) {
                "monica_backup_$timestamp$suffix.enc.zip"
            } else {
                "monica_backup_$timestamp$suffix.zip"
            }
            val remotePath = "$backupDir/$fileName"
            
            backupTransport().upload(remotePath, file, progress)

            android.util.Log.d("WebDavHelper", "Backup uploaded successfully (${fileSizeMB}MB)")
            
            Result.success(fileName)
        } catch (e: OutOfMemoryError) {
            android.util.Log.e("WebDavHelper", "Out of memory while uploading backup", e)
            // 显式请求垃圾回收
            System.gc()
            Result.failure(Exception(strings.get(R.string.backup_memory_insufficient)))
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.e("WebDavHelper", "Failed to upload backup", e)
            // 将底层异常归一为面向用户的错误消息，同时附带规范化 URL 便于排查
            val message = buildConnectionErrorMessage(
                takagi.ru.monica.webdav.WebDavErrorClassifier.classify(e),
                takagi.ru.monica.webdav.WebDavUrlBuilder.normalizeServer(serverUrl),
                username
            )
            Result.failure(Exception(message, e))
        }
    }
    
    /**
     * 列出所有备份文件
     */
    suspend fun listBackups(): Result<List<BackupFile>> = withContext(Dispatchers.IO) {
        try {
            if (sardine == null) {
                return@withContext Result.failure(Exception("WebDAV not configured"))
            }
            
            val backupDir = getBackupDirectoryPath()
            
            // A listing already establishes whether the directory exists. Avoid a second
            // PROPFIND; backup cleanup and the visible list share the server's request budget.
            val resources = try {
                sardine!!.list(collectionUrl(backupDir))
            } catch (error: Exception) {
                if (takagi.ru.monica.webdav.WebDavErrorClassifier.classify(error).kind ==
                    takagi.ru.monica.webdav.WebDavErrorKind.NotFound) {
                    return@withContext Result.success(emptyList())
                }
                throw error
            }
            
            val backups = resources
                .filter { !it.isDirectory && it.name.endsWith(".zip") }
                .map { resource ->
                    BackupFile(
                        name = resource.name,
                        path = resource.href.toString(),
                        size = resource.contentLength ?: 0,
                        modified = resource.modified ?: Date(0L)
                    )
                }
                .sortedByDescending { it.modified }
            
            Result.success(backups)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    /**
     * 下载备份文件
     */
    suspend fun downloadBackup(backupFile: BackupFile, destFile: File,
        progress: TransferProgressReporter = TransferProgressReporter.None): Result<File> = withContext(Dispatchers.IO) {
        try {
            if (sardine == null) {
                return@withContext Result.failure(Exception("WebDAV not configured"))
            }
            
            val remotePath = getBackupFilePath(backupFile.name)
            
            backupTransport().download(remotePath, destFile, progress)

            Result.success(destFile)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    /**
     * Apply the configured count limit, or the existing age policy when it is disabled.
     * Permanent backups are never automatically deleted.
     */
    suspend fun cleanupBackups(protectedBackupName: String? = null): Result<Int> = withContext(Dispatchers.IO) {
        try {
            if (sardine == null) {
                return@withContext Result.failure(Exception("WebDAV not configured"))
            }

            val result = listBackups()
            if (result.isFailure) {
                return@withContext Result.failure(result.exceptionOrNull()!!)
            }

            val backups = result.getOrNull() ?: emptyList()
            var deletedCount = 0

            val expiredBackups = BackupRetentionPolicy.backupsToDelete(
                backups = backups.filter { BackupRetentionPolicy.isManagedTemporaryBackup(it.name) },
                config = getBackupRetentionConfig(),
                protectedBackupName = protectedBackupName
            )
            android.util.Log.i(
                "WebDavHelper",
                "Cleanup scan: total=${backups.size}, " +
                    "temporary=${backups.count { !it.isPermanent }}, candidates=${expiredBackups.size}"
            )

            expiredBackups.forEach { backup ->
                android.util.Log.d("WebDavHelper", "Deleting old backup: ${backup.name}")
                check(deleteBackup(backup).getOrThrow()) { "Failed to delete old backup" }
                deletedCount++
            }

            Result.success(deletedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Mark a backup as permanent by renaming it
     */
    suspend fun markBackupAsPermanent(backup: BackupFile): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            if (sardine == null) {
                return@withContext Result.failure(Exception("WebDAV not configured"))
            }

            if (backup.isPermanent) {
                return@withContext Result.success(true)
            }

            val oldPath = getBackupFilePath(backup.name)
            // Insert _permanent before .zip
            val newName = backup.name.replace(".zip", "${PERMANENT_SUFFIX}.zip")
            val newPath = getBackupFilePath(newName)

            sardine!!.move(oldPath, newPath)
            android.util.Log.d("WebDavHelper", "Marked backup as permanent: ${backup.name} -> $newName")
            
            Result.success(true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Unmark a permanent backup (revert to temporary)
     */
    suspend fun unmarkPermanent(backup: BackupFile): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            if (sardine == null) {
                return@withContext Result.failure(Exception("WebDAV not configured"))
            }

            if (!backup.isPermanent) {
                return@withContext Result.success(true)
            }

            val oldPath = getBackupFilePath(backup.name)
            // Remove _permanent suffix
            val newName = backup.name.replace(PERMANENT_SUFFIX, "")
            val newPath = getBackupFilePath(newName)

            sardine!!.move(oldPath, newPath)
            android.util.Log.d("WebDavHelper", "Unmarked permanent backup: ${backup.name} -> $newName")

            Result.success(true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }


    /**
     * 删除备份文件
     */
    suspend fun deleteBackup(backupFile: BackupFile): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            if (sardine == null) {
                android.util.Log.e("WebDavHelper", "Delete failed: WebDAV not configured")
                return@withContext Result.failure(Exception("WebDAV not configured"))
            }
            
            val remotePath = getBackupFilePath(backupFile.name)
            android.util.Log.d("WebDavHelper", "Deleting backup: $remotePath")
            
            sardine!!.delete(remotePath)
            
            android.util.Log.d("WebDavHelper", "Backup deleted successfully: ${backupFile.name}")
            Result.success(true)
        } catch (e: Exception) {
            android.util.Log.e("WebDavHelper", "Delete failed: ${e.message}", e)
            Result.failure(e)
        }
    }
    
    /**
     * 格式化文件大小
     */
    fun formatFileSize(bytes: Long): String {
        return when {
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> "${bytes / 1024} KB"
            else -> String.format("%.2f MB", bytes / (1024.0 * 1024.0))
        }
    }
    
    /**
     * 获取加密配置
     */
    data class EncryptionConfig(
        val enabled: Boolean,
        val password: String
    )

    fun getEncryptionConfig(): EncryptionConfig {
        return EncryptionConfig(enableEncryption, encryptionPassword)
    }

    /**
     * 设置加密配置
     */
    fun setEncryptionConfig(enabled: Boolean, password: String) {
        enableEncryption = enabled
        encryptionPassword = password
        saveConfig()
    }

    private fun migrateLegacyConfigIfNeeded(prefs: android.content.SharedPreferences) {
        val legacyServerUrl = prefs.getString(KEY_SERVER_URL, null)
        val legacyUsername = prefs.getString(KEY_USERNAME, null)
        val legacyPassword = prefs.getString(KEY_PASSWORD, null)
        val legacyEncryptionPassword = prefs.getString(KEY_ENCRYPTION_PASSWORD, null)
        val hasLegacyValues =
            !legacyServerUrl.isNullOrBlank() ||
                !legacyUsername.isNullOrBlank() ||
                !legacyPassword.isNullOrBlank() ||
                !legacyEncryptionPassword.isNullOrBlank()
        if (!hasLegacyValues) return

        if (securityManager.getProtectedString(SECURE_KEY_SERVER_URL).isNullOrBlank()) {
            securityManager.putProtectedString(SECURE_KEY_SERVER_URL, legacyServerUrl)
        }
        if (securityManager.getProtectedString(SECURE_KEY_USERNAME).isNullOrBlank()) {
            securityManager.putProtectedString(SECURE_KEY_USERNAME, legacyUsername)
        }
        if (securityManager.getProtectedString(SECURE_KEY_PASSWORD).isNullOrBlank()) {
            securityManager.putProtectedString(SECURE_KEY_PASSWORD, legacyPassword)
        }
        if (securityManager.getProtectedString(SECURE_KEY_ENCRYPTION_PASSWORD).isNullOrBlank()) {
            securityManager.putProtectedString(
                SECURE_KEY_ENCRYPTION_PASSWORD,
                legacyEncryptionPassword
            )
        }

        prefs.edit()
            .remove(KEY_SERVER_URL)
            .remove(KEY_USERNAME)
            .remove(KEY_PASSWORD)
            .remove(KEY_ENCRYPTION_PASSWORD)
            .apply()
    }

    private fun encryptSensitiveBackupValue(value: String?, backupEncryptPassword: String?): String? {
        val sanitizedValue = value ?: return null
        val password = backupEncryptPassword ?: return null
        return EncryptionHelper.encryptString(sanitizedValue, password, strings)
    }

    private fun decryptBackupValueWithLegacyFallback(value: String?, decryptPassword: String?): String? {
        val sanitizedValue = value?.takeIf { it.isNotBlank() } ?: return null
        val candidatePasswords = buildList {
            decryptPassword?.takeIf { it.isNotEmpty() }?.let(::add)
            if (decryptPassword.isNullOrEmpty()) {
                add(LEGACY_WEBDAV_BACKUP_FALLBACK_KEY)
            }
        }

        var lastError: Exception? = null
        for (candidate in candidatePasswords) {
            try {
                return EncryptionHelper.decryptString(sanitizedValue, candidate, strings)
            } catch (e: Exception) {
                lastError = e
            }
        }

        throw lastError ?: IllegalStateException("No backup decryption password available")
    }

    private fun decryptSensitiveBackupValue(value: String?, backupEncryptPassword: String?): String? {
        return decryptBackupValueWithLegacyFallback(value, backupEncryptPassword)
    }

    private suspend fun restoreBitwardenVaultBackups(
        backups: List<BitwardenVaultBackupEntry>,
        decryptPassword: String?,
        warnings: MutableList<String>,
    ): Int {
        if (backups.isEmpty()) return 0

        val bitwardenRepository = takagi.ru.monica.bitwarden.repository.BitwardenRepository.getInstance(context)
        val appGeneration = takagi.ru.monica.security.SessionManager.lockGeneration.value
        val selection = bitwardenRepository.beginVaultConfigurationRestoreSelection(appGeneration)
        var preferredNewId: Long? = null
        var restoredCount = 0

        backups.forEach { backup ->
            val displayEmail = backup.email.trim()
            if (displayEmail.isEmpty()) {
                return@forEach
            }

            try {
                val canonicalEmail = takagi.ru.monica.bitwarden.BitwardenVaultIdentity
                    .canonicalizeEmail(displayEmail)
                val environment = backup.transport?.let {
                    BitwardenTransportBackupCodec.open(it, backup.serverUrl, backup.apiUrl, backup.identityUrl,
                        displayEmail, backup.userId, decryptPassword, strings)
                } ?: BitwardenTransportBackupCodec.legacyEnvironment(backup.serverUrl, backup.apiUrl, backup.identityUrl)
                val serverUrl = environment.base.toString()
                val accountKey = takagi.ru.monica.bitwarden.BitwardenVaultIdentity.buildAccountKey(
                    serverUrl = serverUrl,
                    userId = backup.userId,
                    canonicalEmail = canonicalEmail
                )
                val defaultKdfIterations = when (backup.kdfType) {
                    takagi.ru.monica.data.bitwarden.BitwardenVault.KDF_TYPE_ARGON2ID ->
                        takagi.ru.monica.data.bitwarden.BitwardenVault.DEFAULT_ARGON2_ITERATIONS
                    else -> takagi.ru.monica.data.bitwarden.BitwardenVault.DEFAULT_PBKDF2_ITERATIONS
                }
                val now = System.currentTimeMillis()
                val restoredVault = takagi.ru.monica.data.bitwarden.BitwardenVault(
                    // Source-device IDs are never allocation authority on this device.
                    id = 0,
                    email = displayEmail,
                    canonicalEmail = canonicalEmail,
                    userId = backup.userId?.trim()?.ifBlank { null },
                    accountKey = accountKey,
                    displayName = backup.displayName?.trim()?.ifBlank { null },
                    serverUrl = serverUrl,
                    identityUrl = environment.identity.toString(),
                    apiUrl = environment.api.toString(),
                    eventsUrl = backup.eventsUrl?.trim()?.ifBlank { null },
                    encryptedAccessToken = decryptSensitiveBackupValue(backup.encryptedAccessToken, decryptPassword),
                    encryptedRefreshToken = decryptSensitiveBackupValue(backup.encryptedRefreshToken, decryptPassword),
                    accessTokenExpiresAt = backup.accessTokenExpiresAt,
                    encryptedMasterKey = decryptSensitiveBackupValue(backup.encryptedMasterKey, decryptPassword),
                    encryptedEncKey = decryptSensitiveBackupValue(backup.encryptedEncKey, decryptPassword),
                    encryptedMacKey = decryptSensitiveBackupValue(backup.encryptedMacKey, decryptPassword),
                    kdfType = backup.kdfType,
                    kdfIterations = backup.kdfIterations.takeIf { it > 0 } ?: defaultKdfIterations,
                    kdfMemory = backup.kdfMemory,
                    kdfParallelism = backup.kdfParallelism,
                    lastSyncAt = backup.lastSyncAt,
                    lastFullSyncAt = backup.lastFullSyncAt,
                    revisionDate = backup.revisionDate?.trim()?.ifBlank { null },
                    isDefault = backup.isDefault,
                    isLocked = true,
                    isConnected = backup.isConnected,
                    syncEnabled = backup.syncEnabled,
                    createdAt = backup.createdAt.takeIf { it > 0 } ?: now,
                    updatedAt = now,
                )

                // The repository rechecks duplicates under its publication gate. Existing accounts,
                // records, queues, default and active selections remain intact; only missing accounts
                // receive a fresh local ID and protected reference. No restored account is unlocked.
                val restoredId = bitwardenRepository.restoreVaultConfigurationFromBackup(
                    restoredVault, environment.takeIf { backup.transport != null }, appGeneration, selection,
                )
                if (restoredId != null) {
                    if (backup.isDefault && preferredNewId == null) preferredNewId = restoredId
                    restoredCount++
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("WebDavHelper", "Bitwarden configuration restore rejected; existing state retained")
                warnings.add(strings.get(R.string.backup_report_restore_failed, "Bitwarden",
                    strings.get(R.string.import_data_unknown_error)))
            }
        }

        bitwardenRepository.finishVaultConfigurationRestoreSelection(selection, preferredNewId)
        return restoredCount
    }
}

/**
 * Backup file info
 */
data class BackupFile(
    val name: String,
    val path: String,
    val size: Long,
    val modified: Date
) {
    val isPermanent: Boolean
        get() = name.contains("_permanent")
    
    val isExpiring: Boolean
        get() {
            if (isPermanent) return false
            // Expiring if older than 50 days (10 days left until 60 days limit)
            val fiftyDaysAgo = System.currentTimeMillis() - (50L * 24 * 60 * 60 * 1000)
            return modified.time > 0L && modified.time < fiftyDaysAgo
        }

    /**
     * 判断是否为加密文件
     */
    fun isEncrypted(): Boolean {
        return name.endsWith(".enc.zip") || name.endsWith(".enc_permanent.zip")
    }
}

data class BackupContent(
    val passwords: List<PasswordEntry>,
    val secureItems: List<DataExportImportManager.ExportItem>,
    val passkeys: List<PasskeyEntry> = emptyList(),
    val steamMaFiles: List<SteamMaFilePayload> = emptyList(),
    val customFieldsMap: Map<Long, List<CustomFieldBackupEntry>> = emptyMap(),
    val passwordHistory: List<PasswordHistoryBackupEntry> = emptyList(),
    val portableAttachments: takagi.ru.monica.attachments.backup.PortableAttachmentBackup.RestorePlan =
        takagi.ru.monica.attachments.backup.PortableAttachmentBackup.RestorePlan(),
    /**
     * 从备份 zip 里解析出来的 LOCAL 附件清单。
     *
     * 仅包含元数据——对应的密文 blob 在 zip 扫描阶段已经拷到 `filesDir/secure_attachments/`。
     * 实际写入 attachments 表的时机是 [BackupRestoreApplier.applyRestoreResult]，需要等
     * 密码拿到新 id 之后按 `passwordIdMap` 重映射 `parentPasswordId`。
     */
    val attachments: List<takagi.ru.monica.attachments.backup.AttachmentBackupCodec.Entry> = emptyList(),
    val nativeTokens: List<takagi.ru.monica.transfer.NativeTokenBackup> = emptyList(),
)

/**
 * 恢复结果 - 包含恢复的内容和详细报告
 */
data class RestoreResult(
    val content: BackupContent,
    val report: RestoreReport,
    val monicaConfigDetected: Boolean = false,
    val monicaConfigRestoreSkipped: Boolean = false,
    val restoredMonicaConfigEntries: Int = 0,
    val restartRecommended: Boolean = false,
    val overwriteLocal: Boolean = false,
)


/**
 * 检查网络和时间同步状态
 */
private fun checkNetworkAndTimeSync(context: Context) {
    try {
        // 检查网络连接
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val activeNetworkInfo = connectivityManager.activeNetworkInfo
        
        if (activeNetworkInfo == null || !activeNetworkInfo.isConnected) {
            android.util.Log.w("WebDavHelper", "Network not available, some features may not work properly")
            // 显示网络不可用提示
            android.util.Log.w("WebDavHelper", "网络连接不可用，部分功能可能受限")
        }
        
        // 检查时间同步问题
        try {
            val currentTime = System.currentTimeMillis()
            // 检查时间是否合理 (2001年以后)
            if (currentTime < 1000000000000L) {
                android.util.Log.w("WebDavHelper", "System time appears incorrect, using default time")
                // 使用应用内的时间逻辑
            }
        } catch (e: Exception) {
            android.util.Log.e("WebDavHelper", "Error checking time", e)
        }
    } catch (e: Exception) {
        android.util.Log.e("WebDavHelper", "Error checking network and time sync", e)
    }
}

/**
 * 为用户获取系统服务
 */
private fun getSystemServiceForUser(context: Context, serviceName: String): Any? {
    try {
        // 确保在访问系统服务时提供正确的用户上下文
        return context.getSystemService(serviceName)
    } catch (e: Exception) {
        android.util.Log.e("WebDavHelper", "Error getting system service for user", e)
        // 降级到普通方式
        return context.getSystemService(serviceName)
    }
}
