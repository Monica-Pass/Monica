package takagi.ru.monica.utils

import takagi.ru.monica.sync.VaultSyncReporter
import takagi.ru.monica.sync.VaultSyncStep
import takagi.ru.monica.sync.SyncTarget
import takagi.ru.monica.keepass.KeePassPasskeyNaming
import takagi.ru.monica.keepass.KeePassPasswordEntryWriter
import takagi.ru.monica.keepass.KeePassSecureItemFieldCodec
import takagi.ru.monica.keepass.KeePassPasskeyEntryWriter
import takagi.ru.monica.keepass.KeePassBankCardFieldCodec
import takagi.ru.monica.keepass.KeePassEntryFieldSupport.parseUuid
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_LOCAL_ID
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_CONFLICT_COPY
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_ITEM_ID
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_TOTP_DATA
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_ITEM_TYPE
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_ITEM_DATA
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_ITEM_NOTES
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_IMAGE_PATHS
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_IS_FAVORITE
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_PASSKEY_CREDENTIAL_ID
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_PASSKEY_DATA
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_SSH_ALGORITHM
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_SSH_KEY_SIZE
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_SSH_PUBLIC_KEY
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_SSH_PRIVATE_KEY
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_SSH_FINGERPRINT
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_SSH_COMMENT
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_SSH_FORMAT
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_KEEPASS_XC_TEMPLATE
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_WIFI_SSID
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_WIFI_DATA
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_LOGIN_TYPE
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_APP_PACKAGE_NAME
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_APP_NAME
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_EMAIL
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_PHONE
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_ADDRESS_LINE
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_CITY
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_STATE
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_POSTAL_CODE
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_COUNTRY
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_CARD_NUMBER
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_CARD_HOLDER
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_CARD_EXPIRY
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_CARD_CVV
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_SSO_PROVIDER
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_SSO_REF_ENTRY_ID

import takagi.ru.monica.keepass.KeePassTreeEditor
import takagi.ru.monica.keepass.KeePassTreeEditor.InsertedGroupResult
import takagi.ru.monica.keepass.GroupTraversalContext
import takagi.ru.monica.keepass.KeePassTreeNavigation.findEntryByUuid
import takagi.ru.monica.keepass.KeePassTreeNavigation.anyEntryReferencesHash
import takagi.ru.monica.keepass.KeePassTreeNavigation.resolveRecycleBinUuid
import takagi.ru.monica.keepass.KeePassTreeNavigation.entrySequence
import takagi.ru.monica.keepass.KeePassTreeNavigation.buildGroupTraversalContextIndex
import takagi.ru.monica.keepass.KeePassTreeNavigation.resolveRestoreTargetFromEntryContext
import takagi.ru.monica.keepass.KeePassTreeNavigation.isGroupPathInRecycleBinByMeta
import takagi.ru.monica.keepass.KeePassTreeNavigation.collectEntryContexts
import takagi.ru.monica.keepass.KeePassTreeNavigation.findGroupPathByUuid
import takagi.ru.monica.keepass.KeePassTreeNavigation.findGroupUuidByPath
import takagi.ru.monica.keepass.KeePassTreeNavigation.countEntries
import takagi.ru.monica.keepass.KeePassTreeNavigation.collectEntriesInGroupPath
import takagi.ru.monica.keepass.KeePassNativeSnapshotBuilder.buildCreateEntryChangeSet
import takagi.ru.monica.keepass.KeePassNativeSnapshotBuilder.buildGroupTreeChangePatch
import takagi.ru.monica.keepass.KeePassNativeSnapshotBuilder.toByteStringHash

import takagi.ru.monica.keepass.hasKeePassSourceChangedCause
import takagi.ru.monica.keepass.KeePassRecordCountCache

import takagi.ru.monica.R

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Base64
import android.util.Log
import app.keemobile.kotpass.cryptography.EncryptedValue
import app.keemobile.kotpass.cryptography.format.BaseCiphers
import app.keemobile.kotpass.cryptography.format.TwofishCipher
import app.keemobile.kotpass.database.Credentials
import app.keemobile.kotpass.database.KeePassDatabase
import app.keemobile.kotpass.database.decode
import app.keemobile.kotpass.database.encode
import app.keemobile.kotpass.database.header.KdfParameters
import app.keemobile.kotpass.database.modifiers.binaries
import app.keemobile.kotpass.database.modifiers.modifyBinaries
import app.keemobile.kotpass.database.modifiers.modifyCustomIcons
import app.keemobile.kotpass.database.modifiers.modifyParentGroup
import app.keemobile.kotpass.models.BinaryData
import app.keemobile.kotpass.models.BinaryReference
import app.keemobile.kotpass.models.CustomIcon
import app.keemobile.kotpass.models.Entry
import app.keemobile.kotpass.models.EntryFields
import app.keemobile.kotpass.models.EntryValue
import app.keemobile.kotpass.models.Group
import app.keemobile.kotpass.models.Meta
import androidx.room.withTransaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import takagi.ru.monica.data.KeePassStorageLocation
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.KeePassCipherAlgorithm
import takagi.ru.monica.data.KeePassDatabaseSourceType
import takagi.ru.monica.data.KeePassDatabaseCreationOptions
import takagi.ru.monica.data.KeePassFormatVersion
import takagi.ru.monica.data.KeePassKdfAlgorithm
import takagi.ru.monica.data.KeePassSyncStatus
import takagi.ru.monica.data.KeePassSyncPhase
import takagi.ru.monica.data.LocalKeePassDatabase
import takagi.ru.monica.data.LocalKeePassDatabaseDao
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.PasskeyEntry
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.model.PasswordTags
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.data.isRemoteSource
import takagi.ru.monica.data.KeepassRemoteSyncState
import takagi.ru.monica.data.passwordWriteAvailability
import takagi.ru.monica.data.resolvedActiveFilePath
import takagi.ru.monica.data.resolvedActiveStorageLocation
import takagi.ru.monica.data.model.SshKeyData
import takagi.ru.monica.data.model.SshKeyDataCodec
import takagi.ru.monica.data.model.TotpData
import takagi.ru.monica.keepass.KeePassDxPasskeyCodec
import takagi.ru.monica.keepass.KeePassChangeOperation
import takagi.ru.monica.keepass.KeePassChangeConflictException
import takagi.ru.monica.keepass.KeePassChangeSet
import takagi.ru.monica.keepass.KeePassChangeSetApplier
import takagi.ru.monica.keepass.KeePassChangeTarget
import takagi.ru.monica.keepass.KeePassAttachmentChangePatch
import takagi.ru.monica.keepass.KeePassEntryPresentationPatch
import takagi.ru.monica.keepass.KeePassCustomIconPoolChangePatch
import takagi.ru.monica.keepass.KeePassFieldChangePatch
import takagi.ru.monica.keepass.KeePassCustomIconPoolItemPatch
import takagi.ru.monica.keepass.KeePassEntryFingerprint
import takagi.ru.monica.keepass.KeePassFieldChange
import takagi.ru.monica.keepass.KeePassHistoryChangePatch
import takagi.ru.monica.keepass.KeePassPendingChangeBaseSnapshot
import takagi.ru.monica.keepass.KeePassPendingChangeRepository
import takagi.ru.monica.keepass.KeePassPendingFlushPlan
import takagi.ru.monica.keepass.KeePassPendingFlushPlanner
import takagi.ru.monica.keepass.KeePassRemoteRebase
import takagi.ru.monica.keepass.KeePassStructureChangePatch
import takagi.ru.monica.keepass.KeePassManagedFieldScope
import takagi.ru.monica.keepass.KeePassEntryFieldPatch
import takagi.ru.monica.keepass.KeePassFieldRegistry
import takagi.ru.monica.keepass.KeePassNativeMutation
import takagi.ru.monica.keepass.KeePassNativeBrowserBuilder
import takagi.ru.monica.keepass.KeePassNativeBrowserSnapshot
import takagi.ru.monica.keepass.KeePassNativeEntryIdentity
import takagi.ru.monica.keepass.KeePassNativeEntryRecord
import takagi.ru.monica.keepass.KeePassNativeEntryPresentationUpdate
import takagi.ru.monica.keepass.KeePassNativeCustomIconPoolUpdate
import takagi.ru.monica.keepass.KeePassCustomIconEditor
import takagi.ru.monica.keepass.KeePassNativeGroupIdentity
import takagi.ru.monica.keepass.KeePassNativeGroupRecord
import takagi.ru.monica.keepass.KeePassNativeSearch
import takagi.ru.monica.keepass.KeePassNativeSearchOptions
import takagi.ru.monica.keepass.KeePassNativeSearchResult
import takagi.ru.monica.keepass.KeePassNativeSession
import takagi.ru.monica.keepass.KeePassNativeSessionBuilder
import takagi.ru.monica.keepass.KeePassNativeSessionCache
import takagi.ru.monica.keepass.KeePassEncodeBufferPolicy
import takagi.ru.monica.keepass.KeePassDatabaseCredentialEditor
import takagi.ru.monica.keepass.KeePassDatabaseAccessPolicy
import takagi.ru.monica.keepass.KeePassDatabaseSettingsEditor
import takagi.ru.monica.keepass.KeePassDatabaseSettingsSnapshot
import takagi.ru.monica.keepass.KeePassDatabaseSettingsUpdate
import takagi.ru.monica.keepass.KeePassKeyFileChangeMode
import takagi.ru.monica.keepass.KeePassMasterCredentialChangeResult
import takagi.ru.monica.keepass.SharedPreferencesKeePassDatabaseAccessPolicy
import takagi.ru.monica.keepass.KeePassProjectionIndexGate
import takagi.ru.monica.keepass.KeePassProjectionKind
import takagi.ru.monica.keepass.KeePassProjectionRefreshDecision
import takagi.ru.monica.keepass.KeePassLosslessTransfer
import takagi.ru.monica.keepass.KeePassNativeEntryTransferPayload
import takagi.ru.monica.keepass.KeePassRecycleBinPolicy
import takagi.ru.monica.keepass.KeePassRecoveryStore
import takagi.ru.monica.keepass.KeePassRecoveryRecord
import takagi.ru.monica.keepass.KeePassRecoveryCopy
import takagi.ru.monica.keepass.GoogleDriveKeePassRevision
import takagi.ru.monica.keepass.KeePassSourceRevision
import takagi.ru.monica.keepass.KeePassSourceChangedException
import takagi.ru.monica.keepass.KeePassSourceSafety
import takagi.ru.monica.keepass.KeePassTargetFirstTransfer
import takagi.ru.monica.keepass.KeePassConflictCenter
import takagi.ru.monica.keepass.KeePassConflictDecision
import takagi.ru.monica.keepass.KeePassConflictResolutionSide
import takagi.ru.monica.keepass.KeePassRemoteConflictPreview
import takagi.ru.monica.keepass.KeePassRemoteConflictResolution
import takagi.ru.monica.keepass.KeePassDatabaseMaintenance
import takagi.ru.monica.keepass.KeePassIntegrityReport
import takagi.ru.monica.keepass.KeePassMaintenanceExecution
import takagi.ru.monica.keepass.KeePassMaintenanceOptions
import takagi.ru.monica.keepass.KeePassNativeDatabaseMerge
import takagi.ru.monica.keepass.KeePassNativeDeleteMode
import takagi.ru.monica.keepass.KeePassNativeGroupUpdate
import takagi.ru.monica.keepass.KeePassNativeManagement
import takagi.ru.monica.keepass.KeePassTemplateEngine
import takagi.ru.monica.keepass.KeePassWritePreflight
import takagi.ru.monica.keepass.KeePassWritePreflightResult
import takagi.ru.monica.keepass.KeePassPasskeySyncCodec
import takagi.ru.monica.keepass.KeePassSecureItemPhotoAttachments
import takagi.ru.monica.keepass.KeePassTotpCodec
import takagi.ru.monica.keepass.KeePassSecureItemPayload
import takagi.ru.monica.passkey.PasskeyCredentialIdCodec
import takagi.ru.monica.passkey.PasskeyPrivateKeyStore
import takagi.ru.monica.attachments.executor.KeePassAttachmentRef
import takagi.ru.monica.attachments.facade.AttachmentUriMetadata
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.sync.SyncDiagnostics
import takagi.ru.monica.util.ImageManager
import takagi.ru.monica.util.TotpDataResolver
import takagi.ru.monica.workers.KeePassRemoteUploadWorker
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.util.Date
import java.util.LinkedHashMap
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors

data class KeePassEntryData(
    val title: String,
    val username: String,
    val password: String,
    val url: String,
    val notes: String,
    val appPackageName: String = "",
    val appName: String = "",
    val email: String = "",
    val phone: String = "",
    val addressLine: String = "",
    val city: String = "",
    val state: String = "",
    val zipCode: String = "",
    val country: String = "",
    val creditCardNumber: String = "",
    val creditCardHolder: String = "",
    val creditCardExpiry: String = "",
    val creditCardCVV: String = "",
    val sshKeyData: String = "",
    val monicaLocalId: Long?,
    val entryUuid: String?,
    val groupPath: String?,
    val groupUuid: String?,
    val isInRecycleBin: Boolean,
    /** 取值 `PASSWORD` / `SSO` / `WIFI`；用于还原 [PasswordEntry.loginType]。 */
    val loginType: String = "PASSWORD",
    val ssoProvider: String = "",
    val ssoRefEntryId: Long? = null,
    /** [takagi.ru.monica.data.model.WifiData] 的 JSON，仅在 WIFI 条目上有值。 */
    val wifiMetadata: String = "",
    val customFields: List<KeePassCustomFieldData> = emptyList(),
    val hasPasskeyFields: Boolean = false,
    /** Complete OTP payload read from the native entry, before local encryption. */
    val authenticatorKey: String = "",
    val createdAtMillis: Long? = null,
    val updatedAtMillis: Long? = null,
    val monicaPresentation: Map<String, String> = emptyMap(),
)

data class KeePassCustomFieldData(
    val title: String,
    val value: String,
    val isProtected: Boolean,
    val sortOrder: Int = 0,
    val fromPortableField: Boolean = false
)

/** Minimal request-lifetime projection; no photo restoration or Room mirror writes. */
internal data class KeePassAutofillSnapshot(
    val revision: KeePassSourceRevision,
    val entries: List<KeePassEntryData>,
    val groups: List<String>,
)

internal data class KeePassRawStringField(
    val key: String,
    val value: String,
    val isProtected: Boolean
)

internal fun isLikelyKeePassRecycleBinPath(groupPath: String?): Boolean {
    val recycleNames = setOf("recyclebin", "trash", "回收站")
    return decodeKeePassPathSegments(groupPath).any { segment ->
        segment.lowercase(Locale.ROOT).replace(" ", "") in recycleNames
    }
}

data class KeePassGroupInfo(
    val name: String,
    val path: String,
    val uuid: String?,
    val depth: Int = 0,
    val displayPath: String = path,
    val parentUuid: String? = null,
)

data class KeePassSecureItemData(
    val item: SecureItem,
    val sourceMonicaId: Long?,
    val isInRecycleBin: Boolean
)

data class KeePassWorkspaceSnapshot(
    val passwords: List<KeePassEntryData>,
    val secureItems: List<KeePassSecureItemData>,
    val groups: List<KeePassGroupInfo>,
    val sessionRevision: String? = null,
    val passkeys: List<Pair<UUID, PasskeyEntry>> = emptyList(),
)

/** A null workspace means the exact cached browser instance is still current. */
internal data class KeePassMonicaWorkspaceRead(
    val sourceBrowser: KeePassNativeBrowserSnapshot,
    val workspace: KeePassWorkspaceSnapshot?,
    val passwordProjection: KeePassMonicaPasswordProjection? = null,
)

/** Per-store, in-memory projection inputs; never retains database credentials. */
internal data class KeePassMonicaPasswordProjection(
    val databaseId: Long,
    val contexts: List<EntryTraversalContext>,
    val passwords: List<KeePassEntryData>,
    val hasRecycleBinMeta: Boolean,
    val hasReferences: Boolean,
)

/**
 * Kotpass owns and closes the sink created around the supplied stream while encoding.
 * Do not flush or sync [output] after [KeePassDatabase.encode] returns: the underlying
 * [FileOutputStream] is already closed at that point.
 */
internal fun encodeKeePassDatabaseArtifactFile(
    keePassDatabase: KeePassDatabase,
    destination: File,
): KeePassSourceRevision {
    FileOutputStream(destination).use { output ->
        KeePassCodecSupport.encodeArtifact(keePassDatabase, output)
    }
    return KeePassSourceSafety.revisionOf(destination)
}

data class KeePassDatabaseDiagnostics(
    val entryCount: Int,
    val creationOptions: KeePassDatabaseCreationOptions
)

data class KeePassRestoreTarget(
    val groupPath: String?,
    val groupUuid: String?
)

data class KeePassConflictResolutionResult(
    val mergedBytes: ByteArray,
    val conflictCopyCount: Int
)

data class KeePassNativeEntryTransferResult(
    val sourceDatabaseId: Long,
    val sourceEntryUuid: String,
    val targetDatabaseId: Long,
    val targetEntryUuid: String,
    val targetGroupUuid: String,
    val moved: Boolean
)

internal data class EntryTraversalContext(
    val entry: Entry,
    val groupPath: String?,
    val groupUuid: UUID?,
    val isInRecycleBinByMeta: Boolean
)

private data class RemovedEntryContext(
    val entry: Entry,
    val previousParentUuid: UUID
)

private data class RemoteConflictEntrySnapshot(
    val entry: Entry,
    val groupPath: String?,
    val signature: String
)

private data class InternalConflictResolutionResult(
    val mergedDatabase: KeePassDatabase,
    val mergedBytes: ByteArray,
    val conflictCopyCount: Int
)

private data class RemoteSyncOutcome(
    val writeResult: FileSourceWriteResult,
    val finalBytes: ByteArray,
    val finalDatabase: KeePassDatabase,
    val finalRevision: KeePassSourceRevision,
    val conflictCopyCount: Int = 0
)

private data class CurrentRemoteConflictContext(
    val database: LocalKeePassDatabase,
    val credentials: Credentials,
    val localDatabase: KeePassDatabase,
    val localBytes: ByteArray,
    val baseDatabase: KeePassDatabase,
    val baseBytes: ByteArray,
    val remoteDatabase: KeePassDatabase,
    val remoteBytes: ByteArray,
    val remoteStat: FileSourceStat,
    val fileSource: KeePassFileSource
)

internal data class RemoteKdbxVerification(
    val bytes: ByteArray,
    val database: KeePassDatabase,
    val revision: KeePassSourceRevision
) {
    val hash: String
        get() = revision.sha256
}

data class KeePassRemoteSyncResult(
    val databaseName: String,
    val message: String
)

private enum class KeePassPasswordSkipReason {
    MONICA_SECURE_ITEM,
    PURE_PASSKEY,
    TEMPLATE,
    EMPTY
}

private data class KeePassPasswordEntryAnalysis(
    val data: KeePassEntryData?,
    val skipReason: KeePassPasswordSkipReason?,
    val hasPasskeyFields: Boolean,
    val hasTitle: Boolean,
    val hasUsername: Boolean,
    val hasPassword: Boolean,
    val hasUrl: Boolean,
    val hasNotes: Boolean,
    val fieldNames: List<String>
)

internal fun extractKeePassCustomFieldsForPasswordEntry(
    fields: List<KeePassRawStringField>,
    preserveOpaqueMetadata: Boolean = false
): List<KeePassCustomFieldData> {
    val layout = if (fields.any { it.key.startsWith("Monica.PortableMap.v1.") })
        takagi.ru.monica.keepass.KeePassPortableFields.layout(fields.associate { it.key to (it.value to it.isProtected) }) else null
    val ordered = if (layout == null) fields else {
        val remaining = fields.associateByTo(linkedMapOf()) { it.key }
        remaining.remove(layout.manifest)
        layout.names.mapNotNull(remaining::remove) + remaining.values
    }
    return ordered
        .asSequence()
        .filter { field ->
            val normalizedKey = field.key.trim()
            normalizedKey.isNotBlank() &&
                (!isReservedKeePassPasswordFieldName(normalizedKey) ||
                    (preserveOpaqueMetadata && (normalizedKey.startsWith("Monica") ||
                        KeePassFieldRegistry.roleOf(normalizedKey) == takagi.ru.monica.keepass.KeePassFieldRole.KEEPASS_PASSKEY)))
        }
        .mapIndexed { index, field ->
            (if (layout != null && field.key in layout.wrappers) takagi.ru.monica.keepass.KeePassPortableFields.decode(field.key, field.value, field.isProtected)?.copy(sortOrder = index) else null) ?: KeePassCustomFieldData(
                title = field.key,
                value = field.value,
                isProtected = field.isProtected,
                sortOrder = index
            )
        }
        .toList()
}

private fun isReservedKeePassPasswordFieldName(key: String): Boolean {
    val normalized = key.trim()
    if (normalized.isBlank()) return true
    return KeePassFieldRegistry.isReservedPasswordProjectionField(normalized)
}

class KeePassKdbxService(
    private val context: Context,
    private val dao: LocalKeePassDatabaseDao,
    private val securityManager: SecurityManager
) {
    private val strings = AppLocaleStringResolver(context)
    private val imageManager by lazy { ImageManager(context.applicationContext) }
    private val keyFileStore by lazy { KeePassKeyFileStore(context.applicationContext) }
    private val credentialTransitionStore by lazy {
        KeePassCredentialTransitionStore(
            context = context.applicationContext,
            securityManager = securityManager,
            keyFileStore = keyFileStore
        )
    }
    private val accessPolicy: KeePassDatabaseAccessPolicy by lazy {
        SharedPreferencesKeePassDatabaseAccessPolicy(context.applicationContext)
    }
    private val workingJournal = KeePassWorkingCopyJournal(context, securityManager)
    private val nativeMutation = KeePassNativeMutation()
    private val treeEditor = KeePassTreeEditor(strings, nativeMutation)
    private val passwordEntryWriter = KeePassPasswordEntryWriter(
        nativeMutation = nativeMutation,
        decryptAuthenticatorKey = { value -> securityManager.decryptDataIfMonicaCiphertext(value) },
    )
    private val secureItemFieldCodec = KeePassSecureItemFieldCodec(
        nativeMutation = nativeMutation,
        portableSecureItemDataForKeePass = ::portableSecureItemDataForKeePass,
    )
    private val passkeyEntryWriter = KeePassPasskeyEntryWriter(
        titleSuffix = { KeePassPasskeyNaming.read(context) },
        resolvePrivateKey = { keyReference -> PasskeyPrivateKeyStore.resolve(context, keyReference) },
        exportPrivateKeyPem = { keyMaterial -> PasskeyPrivateKeyStore.exportPem(context, keyMaterial) },
    )
    private val recoveryStore by lazy {
        KeePassRecoveryStore(File(context.filesDir, "keepass_recovery"), strings = strings)
    }

    companion object {
        internal val nativeLockVersions = kotlinx.coroutines.flow.MutableStateFlow<Map<Long, Long>>(emptyMap())
        internal val nativeRecordCountCache = KeePassRecordCountCache(
            { takagi.ru.monica.security.SessionManager.isUnlocked.value },
            { takagi.ru.monica.security.SessionManager.lockGeneration.value },
            { nativeLockVersions.value[it] ?: 0L },
            { SecurityManager.dataReadGeneration.value },
        )
        internal val nativeRecordCounts = nativeRecordCountCache.state
        internal val nativeIconVersions = kotlinx.coroutines.flow.MutableStateFlow<Map<Long, Long>>(emptyMap())

        // Called under loadedDatabaseCache's monitor for every replacement/removal.
        private fun notifyNativeIconsChanged(databaseId: Long) {
            val versions = nativeIconVersions.value
            nativeIconVersions.value = versions + (databaseId to ((versions[databaseId] ?: 0L) + 1L))
        }

        internal fun cachedNativeTags(databaseId: Long, entryUuid: String?, credentialId: String?): List<String> {
            val loaded = synchronized(loadedDatabaseCache) { loadedDatabaseCache[databaseId]?.loaded }
                ?: return emptyList()
            val session = loaded.nativeSession.value
            val tags = if (entryUuid != null) {
                val uuid = runCatching { UUID.fromString(entryUuid) }.getOrNull() ?: return emptyList()
                session.entriesByIdentity[KeePassNativeEntryIdentity(databaseId, uuid)]
                    ?.singleOrNull()?.takeUnless { it.isInRecycleBin }?.entry?.tags
            } else {
                val key = PasskeyCredentialIdCodec.normalize(credentialId) ?: return emptyList()
                session.passkeyTags[key]
            }
            return synchronized(loadedDatabaseCache) {
                tags.takeIf { loadedDatabaseCache[databaseId]?.loaded === loaded }.orEmpty()
            }
        }

        internal fun cachedGroupArtwork(
            databaseId: Long,
            groupUuid: String?,
            path: String,
        ): Pair<app.keemobile.kotpass.constants.PredefinedIcon, app.keemobile.kotpass.models.CustomIcon?>? {
            val loaded = synchronized(loadedDatabaseCache) { loadedDatabaseCache[databaseId]?.loaded }
                ?: return null
            val session = loaded.nativeSession.value
            val node = if (groupUuid != null) {
                val uuid = runCatching { UUID.fromString(groupUuid) }.getOrNull() ?: return null
                session.groupsByIdentity[KeePassNativeGroupIdentity(databaseId, uuid)]?.singleOrNull()
            } else session.groupsByLegacyPath[path]?.singleOrNull()
            val group = node?.takeUnless { it.isInRecycleBin }?.group ?: return null
            val custom = group.customIconUuid?.let(loaded.keePassDatabase.content.meta.customIcons::get)
            return synchronized(loadedDatabaseCache) {
                if (loadedDatabaseCache[databaseId]?.loaded === loaded) group.icon to custom else null
            }
        }

        /** Read only an already-unlocked session. Never load a file or run its KDF for an icon. */
        internal fun cachedNativeCustomIcon(
            databaseId: Long,
            entryUuid: String? = null,
            groupUuid: String? = null,
            groupPath: String? = null,
        ): app.keemobile.kotpass.models.CustomIcon? {
            val loaded = synchronized(loadedDatabaseCache) { loadedDatabaseCache[databaseId]?.loaded }
                ?: return null
            val pool = loaded.keePassDatabase.content.meta.customIcons
            if (pool.isEmpty()) return null
            val session = loaded.nativeSession.value
            val iconUuid = if (entryUuid != null) {
                val uuid = runCatching { UUID.fromString(entryUuid) }.getOrNull() ?: return null
                session.entriesByIdentity[KeePassNativeEntryIdentity(databaseId, uuid)]?.singleOrNull()?.entry?.customIconUuid
            } else if (groupUuid != null) {
                val uuid = runCatching { UUID.fromString(groupUuid) }.getOrNull() ?: return null
                session.groupsByIdentity[KeePassNativeGroupIdentity(databaseId, uuid)]?.singleOrNull()?.group?.customIconUuid
            } else {
                groupPath?.let { session.groupsByLegacyPath[it]?.singleOrNull()?.group?.customIconUuid }
            }
            val icon = iconUuid?.let(pool::get)
            // A lock or save may have replaced the session while its lazy UUID map was built.
            return synchronized(loadedDatabaseCache) {
                icon.takeIf { loadedDatabaseCache[databaseId]?.loaded === loaded }
            }
        }
        private const val TAG = "KeePassKdbxService"
        // Keep unknown-source cache short, but keep known internal files effectively "always warm".
        private const val UNKNOWN_SOURCE_CACHE_TTL_MS = 60_000L
        private const val PENDING_CHANGE_UPLOAD_RETRY_DELAY_MILLIS = 30_000L
        // Keep only the active database plus a tiny LRU warm set. Monica users may register many KDBX files.
        private const val MAX_WARM_CACHED_DATABASES = 2
        // Disable post-write full decode verification for normal writes to reduce save latency.
        // The database is still encoded by the library and written atomically/with rollback paths.
        private const val ENABLE_POST_WRITE_DECODE_VERIFICATION = false
        private const val MIB_BYTES = 1024L * 1024L
        private const val REMOTE_CONFLICT_TITLE_SUFFIX = "[远端冲突副本]"
        // kotpass decode 在并发下可能触发 native 崩溃，必须跨实例串行化。
        private val globalDecodeMutex = Mutex()
        // 部分设备/ABI 下 decode 在不同工作线程切换时更易触发 native 崩溃，固定到单线程执行更稳。
        private val decodeExecutor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "KeePassDecodeThread").apply { isDaemon = true }
        }
        private val decodeDispatcher = decodeExecutor.asCoroutineDispatcher()
        // 同一个远端 KeePass 数据库只能有一个真实上传执行者。
        private val remoteUploadMutexes = mutableMapOf<Long, Mutex>()
        // 写入采用“读-改-写”原子化；不同数据库可独立排队，跨库操作按 ID 顺序加锁。
        private val databaseMutationMutexes = mutableMapOf<Long, Mutex>()
        // 同一数据库首次打开时只允许一个入口执行解码，避免验证/读取并发触发重复开库。
        private val databaseLoadMutexes = mutableMapOf<Long, Mutex>()
        // 按数据库 ID 维护进程级已解锁会话；不同调用入口共享同一次 KDBX 解码结果。
        private val loadedDatabaseCache = LinkedHashMap<Long, CachedLoadedDatabase>(4, 0.75f, true)
        private fun newSessionCache() = KeePassNativeSessionCache { databaseId, sourceRevision, database ->
            KeePassNativeSessionBuilder.build(
                databaseId = databaseId,
                sourceRevision = sourceRevision,
                database = database,
                pathKeyBuilder = ::buildKeePassPathKey
            )
        }
        @Volatile private var nativeSessionCache = newSessionCache()
        @Volatile private var nativeProjectionBundleCache = KeePassNativeProjectionBundleCache()

        internal fun clearDecodedSessions() {
            synchronized(loadedDatabaseCache) {
                val ids = loadedDatabaseCache.keys.toList()
                loadedDatabaseCache.clear()
                activeDatabaseId = null
                // In-flight lazy projections retain their old cache, never the next session's.
                nativeSessionCache = newSessionCache()
                nativeProjectionBundleCache = KeePassNativeProjectionBundleCache()
                projectionIndexGate.clear()
                ids.forEach(::notifyNativeIconsChanged)
            }
        }
        private val projectionIndexGate = KeePassProjectionIndexGate()
        private var activeDatabaseId: Long? = null
        // 跨实例缓存失效信号：某实例更新数据库绑定后，其他实例的本地缓存应立即失效。
        private val externallyInvalidatedDatabaseIds = mutableSetOf<Long>()

        suspend fun <T> withGlobalDecodeLock(block: () -> T): T {
            return globalDecodeMutex.withLock { block() }
        }

        private fun mutationMutexForDatabase(databaseId: Long): Mutex {
            return synchronized(databaseMutationMutexes) {
                databaseMutationMutexes.getOrPut(databaseId) { Mutex() }
            }
        }

        private fun loadMutexForDatabase(databaseId: Long): Mutex {
            return synchronized(databaseLoadMutexes) {
                databaseLoadMutexes.getOrPut(databaseId) { Mutex() }
            }
        }

        private fun remoteUploadMutex(databaseId: Long): Mutex {
            return synchronized(remoteUploadMutexes) {
                remoteUploadMutexes.getOrPut(databaseId) { Mutex() }
            }
        }

        @Synchronized
        internal fun invalidateChangedRecord(record: KeePassRecordCountCache.Record) {
            val databaseId = record.scope.databaseId
            synchronized(loadedDatabaseCache) {
                if (nativeRecordCountCache.current(databaseId) == record) invalidateProcessCache(databaseId)
            }
        }

        @Synchronized
        fun invalidateProcessCache(databaseId: Long) {
            synchronized(loadedDatabaseCache) {
                loadedDatabaseCache.remove(databaseId)
                nativeRecordCountCache.invalidate(databaseId)
                notifyNativeIconsChanged(databaseId)
                if (activeDatabaseId == databaseId) {
                    activeDatabaseId = null
                }
            }
            nativeSessionCache.invalidate(databaseId)
            nativeProjectionBundleCache.invalidate(databaseId)
            projectionIndexGate.invalidate(databaseId)
            externallyInvalidatedDatabaseIds += databaseId
        }

        fun markDatabaseActive(databaseId: Long) {
            synchronized(loadedDatabaseCache) {
                activeDatabaseId = databaseId
                trimLoadedDatabaseCacheLocked()
            }
        }

        fun clearActiveDatabase(databaseId: Long? = null) {
            synchronized(loadedDatabaseCache) {
                if (databaseId == null || activeDatabaseId == databaseId) {
                    activeDatabaseId = null
                }
                trimLoadedDatabaseCacheLocked()
            }
        }

        fun trimInactiveCaches() {
            synchronized(loadedDatabaseCache) {
                trimLoadedDatabaseCacheLocked()
            }
        }

        private fun trimLoadedDatabaseCacheLocked() {
            val activeId = activeDatabaseId
            var warmCount = loadedDatabaseCache.keys.count { it != activeId }
            val iterator = loadedDatabaseCache.entries.iterator()
            while (warmCount > MAX_WARM_CACHED_DATABASES && iterator.hasNext()) {
                val entry = iterator.next()
                if (entry.key == activeId) continue
                val evictedDatabaseId = entry.key
                iterator.remove()
                notifyNativeIconsChanged(evictedDatabaseId)
                nativeSessionCache.invalidate(evictedDatabaseId)
                nativeProjectionBundleCache.invalidate(evictedDatabaseId)
                projectionIndexGate.invalidate(evictedDatabaseId)
                warmCount--
            }
        }

        @Synchronized
        private fun consumeProcessCacheInvalidation(databaseId: Long): Boolean {
            return externallyInvalidatedDatabaseIds.remove(databaseId)
        }

        fun inferCreationOptions(keePassDatabase: KeePassDatabase): KeePassDatabaseCreationOptions {
            val resolved = when (keePassDatabase) {
                is KeePassDatabase.Ver3x -> KeePassDatabaseCreationOptions(
                    formatVersion = KeePassFormatVersion.KDBX3,
                    cipherAlgorithm = resolveCipherAlgorithm(keePassDatabase.header.cipherId),
                    kdfAlgorithm = KeePassKdfAlgorithm.AES_KDF,
                    transformRounds = keePassDatabase.header.transformRounds.toLong(),
                    memoryBytes = KeePassDatabaseCreationOptions.DEFAULT_ARGON_MEMORY_BYTES,
                    parallelism = 1
                )
                is KeePassDatabase.Ver4x -> {
                    val kdf = keePassDatabase.header.kdfParameters
                    when (kdf) {
                        is KdfParameters.Aes -> KeePassDatabaseCreationOptions(
                            formatVersion = KeePassFormatVersion.KDBX4,
                            cipherAlgorithm = resolveCipherAlgorithm(keePassDatabase.header.cipherId),
                            kdfAlgorithm = KeePassKdfAlgorithm.AES_KDF,
                            transformRounds = kdf.rounds.toLong(),
                            memoryBytes = KeePassDatabaseCreationOptions.DEFAULT_ARGON_MEMORY_BYTES,
                            parallelism = 1
                        )
                        is KdfParameters.Argon2 -> KeePassDatabaseCreationOptions(
                            formatVersion = KeePassFormatVersion.KDBX4,
                            cipherAlgorithm = resolveCipherAlgorithm(keePassDatabase.header.cipherId),
                            kdfAlgorithm = if (kdf.variant == KdfParameters.Argon2.Variant.Argon2id) {
                                KeePassKdfAlgorithm.ARGON2ID
                            } else {
                                KeePassKdfAlgorithm.ARGON2D
                            },
                            transformRounds = kdf.iterations.toLong(),
                            memoryBytes = kdf.memory.toLong(),
                            parallelism = kdf.parallelism.toInt()
                        )
                    }
                }
            }
            return resolved.normalized()
        }

        private fun resolveCipherAlgorithm(cipherId: UUID): KeePassCipherAlgorithm {
            return when (cipherId) {
                BaseCiphers.Aes.uuid -> KeePassCipherAlgorithm.AES
                BaseCiphers.ChaCha20.uuid -> KeePassCipherAlgorithm.CHACHA20
                TwofishCipher.uuid -> KeePassCipherAlgorithm.TWOFISH
                else -> KeePassCipherAlgorithm.AES
            }
        }
    }
    
    private data class LoadedDatabase(
        val database: LocalKeePassDatabase,
        val credentials: Credentials,
        val keePassDatabase: KeePassDatabase,
        val nativeSession: Lazy<KeePassNativeSession>,
        val nativeBrowser: Lazy<KeePassNativeBrowserSnapshot>,
        val projectionBundle: Lazy<KeePassNativeProjectionBundle>,
        val sourceEtag: String?,
        val sourceLastModified: String?,
        val sourceSignature: DatabaseSourceSignature?,
        val sourceRevision: KeePassSourceRevision
    )

    private data class CachedLoadedDatabase(
        val loaded: LoadedDatabase,
        val cachedAtMs: Long
    )

    private data class DatabaseSourceSignature(
        val sizeBytes: Long,
        val lastModifiedEpochMs: Long
    )

    private data class DatabaseSnapshot(
        val bytes: ByteArray,
        val etag: String?,
        val lastModified: String?,
        val signature: DatabaseSourceSignature?,
        val revision: KeePassSourceRevision
    )

    /**
     * Re-openable KDBX source.  The parser consumes a stream and the source
     * keeps only a digest and a small header in memory; large database bytes
     * remain on disk or in the provider stream.
     */
    private class DatabaseStreamSource(
        val openStream: () -> InputStream,
        val header: ByteArray,
        val revision: KeePassSourceRevision,
        val etag: String? = null,
        val lastModified: String? = null,
        private val temporaryFile: File? = null,
    ) : AutoCloseable {
        fun readBytes(): ByteArray = openStream().use { it.readBytes() }

        override fun close() {
            temporaryFile?.let { file -> runCatching { file.delete() } }
        }
    }

    private class EncodedDatabaseArtifact(
        val file: File,
        val revision: KeePassSourceRevision,
    ) : AutoCloseable {
        fun readBytes(): ByteArray = file.readBytes()
        override fun close() {
            runCatching { file.delete() }
        }
    }

    private data class MutationPlan<T>(
        val updatedDatabase: KeePassDatabase,
        val result: T,
        val beforeRemoteUpload: (suspend (LocalKeePassDatabase, KeePassSourceRevision) -> Unit)? = null,
        val deferredChanges: List<KeePassChangeSet>? = null,
        val afterWrite: (suspend (LocalKeePassDatabase, KeePassDatabase) -> Unit)? = null
    )

    private data class CredentialsResolution(
        val candidates: List<KeePassCredentialCandidate>
    )

    suspend fun verifyDatabase(
        databaseId: Long,
        passwordOverride: String? = null,
        keyFileUriOverride: Uri? = null
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val diagnostics = inspectDatabase(
                databaseId = databaseId,
                passwordOverride = passwordOverride,
                keyFileUriOverride = keyFileUriOverride
            ).getOrElse { throw it }
            Result.success(diagnostics.entryCount)
        } catch (e: Exception) {
            val mapped = normalizeError(e)
            val code = (mapped as? KeePassOperationException)?.code ?: KeePassErrorCode.IO_READ_WRITE_FAILED
            Log.e(TAG, "verifyDatabase failed (databaseId=$databaseId, code=$code)", mapped)
            Result.failure(mapped)
        }
    }

    suspend fun verifyExternalDatabase(
        fileUri: Uri,
        password: String,
        keyFileUri: Uri? = null
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val diagnostics = inspectExternalDatabase(
                fileUri = fileUri,
                password = password,
                keyFileUri = keyFileUri
            ).getOrElse { throw it }
            Result.success(diagnostics.entryCount)
        } catch (e: Exception) {
            val mapped = normalizeError(e)
            val code = (mapped as? KeePassOperationException)?.code ?: KeePassErrorCode.IO_READ_WRITE_FAILED
            Log.e(
                TAG,
                "verifyExternalDatabase failed (uri=$fileUri, keyFile=${keyFileUri != null}, code=$code)",
                mapped
            )
            Result.failure(mapped)
        }
    }

    suspend fun inspectDatabase(
        databaseId: Long,
        passwordOverride: String? = null,
        keyFileUriOverride: Uri? = null
    ): Result<KeePassDatabaseDiagnostics> = withContext(Dispatchers.IO) {
        try {
            if (passwordOverride == null && keyFileUriOverride == null) {
                val loaded = loadDatabase(databaseId)
                return@withContext Result.success(buildDiagnostics(loaded.keePassDatabase))
            }
            val database = dao.getDatabaseById(databaseId) ?: throw Exception(strings.get(R.string.keepass_connection_status_missing))
            Result.success(inspectCredentialChange(database, passwordOverride, keyFileUriOverride).diagnostics)
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    internal data class VerifiedRegistration(
        val diagnostics: KeePassDatabaseDiagnostics,
        val scope: KeePassRecordCountCache.Scope,
        val revision: KeePassSourceRevision,
        val count: Long,
    )

    internal suspend fun inspectCredentialChange(
        database: LocalKeePassDatabase,
        passwordOverride: String?,
        keyFileUriOverride: Uri? = null,
        keyFileBytesOverride: ByteArray? = null,
    ): VerifiedRegistration = withContext(Dispatchers.IO) {
        val scope = nativeRecordCountCache.capture(database.id)
        val credentials = if (keyFileBytesOverride != null) {
            val password = passwordOverride ?: database.encryptedPassword?.let { securityManager.decryptData(it) }.orEmpty()
            resolveCredentials(password, keyFileBytesOverride)
        } else {
            buildCredentials(database, passwordOverride, keyFileUriOverride)
        }
        openDatabaseStreamSource(database).use { source ->
            val (decoded, _) = decodeDatabaseWithFallback(source, credentials, "databaseId=${database.id}",
                database.resolvedActiveFilePath())
            VerifiedRegistration(buildDiagnostics(decoded), scope, source.revision, activeRecordCount(decoded))
        }
    }

    /** Publish only after the exact registration checked by the user has been saved. */
    internal fun registrationVerified(database: LocalKeePassDatabase, verified: VerifiedRegistration) {
        val id = database.id
        require(id == verified.scope.databaseId)
        synchronized(Companion) {
            synchronized(loadedDatabaseCache) {
                if (nativeRecordCountCache.capture(id) != verified.scope) return
                invalidateProcessCache(id)
                val next = verified.scope.copy(invalidationVersion = verified.scope.invalidationVersion + 1)
                nativeRecordCountCache.publish(next, verified.count, verified.revision, registrationDigest(database))
            }
        }
    }

    internal class DriveInspection(
        val diagnostics: KeePassDatabaseDiagnostics,
        val vault: KeePassDatabase,
        val credentials: Credentials,
        val revision: KeePassSourceRevision,
    )

    internal suspend fun inspectGoogleDriveBytes(bytes: ByteArray, password: String, keyFileUri: Uri?): DriveInspection {
        val started = System.nanoTime()
        val (vault, credentials) = decodeDatabaseWithFallback(bytes, buildCredentialsFromRaw(password, keyFileUri), "google-drive-attach")
        val decoded = System.nanoTime()
        val diagnostics = buildDiagnostics(vault, countOnly = takagi.ru.monica.BuildConfig.DRIVE_SYNC_LAB)
        if (takagi.ru.monica.BuildConfig.DRIVE_SYNC_LAB) {
            Log.d("MonicaSyncDiag", "drive-open decodeMs=${(decoded - started) / 1_000_000} " +
                "countMs=${(System.nanoTime() - decoded) / 1_000_000}")
        }
        return DriveInspection(diagnostics, vault, credentials, KeePassSourceSafety.revisionOf(bytes))
    }

    /** Reuse the authenticated parse only after the new registration has committed. */
    internal suspend fun cacheDriveAttachment(
        registration: LocalKeePassDatabase,
        inspection: DriveInspection,
        scope: KeePassRecordCountCache.Scope,
        session: DriveOpenSession,
    ) {
        val id = registration.id
        if (!session.current() || !scope.authorized || scope.databaseId != id) return
        mutationMutexForDatabase(id).withLock {
            val current = dao.getDatabaseById(id) ?: return
            if (!sameNativeSourceConfiguration(current, registration)) return
            val file = File(context.filesDir, current.resolvedActiveFilePath())
            if (KeePassSourceSafety.revisionOf(file) != inspection.revision || !session.current()) return
            cachePersistedDatabase(current, inspection.credentials, inspection.vault, inspection.revision, null, null, scope)
        }
    }

    suspend fun inspectExternalDatabase(
        fileUri: Uri,
        password: String,
        keyFileUri: Uri? = null,
        keyFileBytes: ByteArray? = null,
    ): Result<KeePassDatabaseDiagnostics> = withContext(Dispatchers.IO) {
        try {
            require(keyFileUri == null || keyFileBytes == null)
            val credentials = resolveCredentials(password, keyFileBytes ?: keyFileUri?.let(::readKeyFileBytes))
            openUriStreamSource(fileUri, strings.get(R.string.storage_error_open_database)).use { source ->
                val (keePassDatabase, _) = decodeDatabaseWithFallback(
                    source = source,
                    credentialsResolution = credentials,
                    sourceLabel = "uri=$fileUri",
                    sourceName = fileUri.lastPathSegment ?: fileUri.toString(),
                )
                Result.success(buildDiagnostics(keePassDatabase))
            }
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    private suspend fun <T> withDatabaseMutationLocks(
        databaseIds: List<Long>,
        localOnly: Boolean = false,
        block: suspend () -> T
    ): T {
        // Always acquire the network gate before the file lock. A working-copy
        // edit only needs the file lock, even while a previous upload is in flight.
        val ids = databaseIds.distinct().sorted()
        val mutexes = ids.flatMap { id ->
            if (localOnly) listOf(mutationMutexForDatabase(id))
            else listOf(remoteUploadMutex(id), mutationMutexForDatabase(id))
        }
        suspend fun lockAt(index: Int): T {
            return if (index >= mutexes.size) {
                for (id in ids) {
                    recoverWorkingCopyLocked(id, nativeRecordCountCache.capture(id))
                }
                block()
            } else {
                mutexes[index].withLock { lockAt(index + 1) }
            }
        }
        return lockAt(0)
    }

    suspend fun syncRemoteDatabase(databaseId: Long): Result<KeePassRemoteSyncResult> = withContext(Dispatchers.IO) {
        val scope = nativeRecordCountCache.capture(databaseId)
        remoteUploadMutex(databaseId).withLock { syncRemoteDatabaseLocked(databaseId, scope) }
    }

    private fun checkSyncSession(scope: KeePassRecordCountCache.Scope) {
        val current = nativeRecordCountCache.capture(scope.databaseId)
        check(scope.authorized && current.authorized && current.appGeneration == scope.appGeneration &&
            current.lockVersion == scope.lockVersion && current.dataGeneration == scope.dataGeneration) {
            "KeePass session changed during sync"
        }
    }

    private suspend fun checkSyncRegistration(scope: KeePassRecordCountCache.Scope, database: LocalKeePassDatabase) {
        val current = dao.getDatabaseById(database.id)
        check(current != null && sameNativeSourceConfiguration(database, current)) { "KeePass source configuration changed" }
        checkSyncSession(scope)
    }

    private suspend fun syncRemoteDatabaseLocked(
        databaseId: Long,
        scope: KeePassRecordCountCache.Scope,
    ): Result<KeePassRemoteSyncResult> {
        return try {
            checkSyncSession(scope)
            val database = dao.getDatabaseById(databaseId)
                ?: throw IOException(strings.get(R.string.keepass_connection_status_missing))
            val syncedDatabaseName = database.name
            if (!database.isRemoteSource() || database.sourceId == null) {
                throw IllegalArgumentException(strings.get(R.string.keepass_error_not_remote))
            }

            val remoteDb = PasswordDatabase.getDatabase(context)
            val remoteSourceDao = remoteDb.keepassRemoteSourceDao()
            val syncStateDao = remoteDb.keepassRemoteSyncStateDao()
            val syncService = RemoteKeePassSyncService(
                databaseDao = dao,
                remoteSourceDao = remoteSourceDao,
                syncStateDao = syncStateDao,
                strings = strings,
            )
            val remoteSource = remoteSourceDao.getSourceById(database.sourceId)
                ?: throw IllegalStateException(strings.get(R.string.keepass_error_remote_source_missing))
            val progress = VaultSyncReporter.forTarget(SyncTarget.KeePassDatabase(databaseId))
            progress?.report(VaultSyncStep.CONNECT)
            val fileSource = createRemoteFileSource(database, remoteSource)
            val workingPath = database.workingCopyPath ?: throw IllegalStateException(strings.get(R.string.keepass_error_working_copy_missing))
            val workingFile = File(context.filesDir, workingPath)
            val fileLock = mutationMutexForDatabase(databaseId)
            fileLock.withLock {
                checkSyncRegistration(scope, database)
                recoverWorkingCopyLocked(databaseId, scope)
                if (!workingFile.isFile) throw IOException(strings.get(R.string.keepass_error_working_copy_missing))
                // A network failure during another refresh must leave the conflict reviewable.
                if (database.lastSyncStatus != KeePassSyncStatus.CONFLICT &&
                    syncStateDao.getState(databaseId)?.syncPhase != KeePassSyncPhase.CONFLICT) {
                    syncService.markComparing(databaseId, null)
                }
            }
            val remoteStat = fileSource.stat()
            if (fileSource is GoogleDriveKeePassFileSource && remoteStat.sha256Checksum != null) {
                progress?.report(VaultSyncStep.COMPARE)
                fileLock.withLock {
                    checkSyncRegistration(scope, database)
                    recoverWorkingCopyLocked(databaseId, scope)
                    val state = syncStateDao.getState(databaseId)
                    if (GoogleDriveKeePassRevision.matchesSyncedCopy(remoteStat, remoteSource.itemId, state, workingFile)) {
                        checkSyncRegistration(scope, database)
                        remoteDb.withTransaction {
                            syncService.markSynchronized(databaseId, remoteStat.versionToken, remoteStat.etag,
                                baseHash = remoteStat.sha256Checksum, workingHash = remoteStat.sha256Checksum)
                        }
                        return Result.success(KeePassRemoteSyncResult(syncedDatabaseName, strings.get(R.string.keepass_sync_up_to_date)))
                    }
                }
            }
            progress?.report(VaultSyncStep.DOWNLOAD)
            val remoteBytes = fileSource.readStable(remoteStat, remoteSource.itemId, strings)
            // A password may have been saved while the remote snapshot was downloading.
            progress?.report(VaultSyncStep.COMPARE)
            val (workingBytes, pendingIds) = fileLock.withLock {
                checkSyncRegistration(scope, database)
                recoverWorkingCopyLocked(databaseId, scope)
                updateRemoteSourceBindingIfNeeded(database, FileSourceWriteResult(remoteId = remoteStat.remoteId, driveId = remoteStat.driveId))
                val workingBytes = workingFile.readBytes()
                val workingHash = GoogleDriveKeePassSupport.sha256Hex(workingBytes)
                val state = syncStateDao.getState(databaseId)
                val baseHash = state?.baseHash
                val remoteHash = GoogleDriveKeePassSupport.sha256Hex(remoteBytes)
                val localHasChanges = workingHash != remoteHash && baseHash != workingHash
                val remoteHasChanges = workingHash != remoteHash && baseHash != remoteHash

                Log.i(
                    TAG,
                    "KeePass remote sync compare databaseId=$databaseId source=${database.sourceType} localHash=${workingHash.take(12)} remoteHash=${remoteHash.take(12)} baseHash=${baseHash?.take(12)} localChanged=$localHasChanges remoteChanged=$remoteHasChanges remoteVersion=${(remoteStat.etag ?: remoteStat.versionToken).orEmpty()}"
                )

                if (remoteHasChanges) {
                    if (!localHasChanges) {
                        syncService.markDownloading(databaseId, workingHash)
                        progress?.report(VaultSyncStep.VERIFY)
                        decodeDatabase(remoteBytes, loadDatabase(databaseId).credentials, sourceName = "remote-sync")
                        checkSyncRegistration(scope, database)
                        progress?.report(VaultSyncStep.SAVE)
                        writeInternalRelative(workingPath, remoteBytes)
                        database.cacheCopyPath?.let { writeInternalRelative(it, remoteBytes) }
                        syncService.markSynchronized(
                            databaseId = databaseId,
                            versionToken = remoteStat.versionToken,
                            etag = remoteStat.etag,
                            baseHash = remoteHash,
                            workingHash = remoteHash
                        )
                        invalidateProcessCache(databaseId)
                        return Result.success(
                            KeePassRemoteSyncResult(syncedDatabaseName, strings.get(R.string.keepass_sync_pulled))
                        )
                    }

                    val conflictMessage = strings.get(R.string.keepass_sync_both_changed)
                    syncService.markConflict(
                        databaseId = databaseId,
                        workingHash = workingHash,
                        failureMessage = conflictMessage
                    )
                    throw IllegalStateException(conflictMessage)
                }

                if (!localHasChanges) {
                    // A previous PUT may have succeeded even though its readback failed.
                    // Only acknowledge the queue after decoding this matching remote copy.
                    val pending = keePassPendingChangeRepository()
                    val ids = if (state?.hasLocalChanges == true && state.workingHash == workingHash) {
                        decodeDatabaseWithFallback(remoteBytes, buildCredentials(database), "service-sync-recovery")
                        checkSyncRegistration(scope, database)
                        pending.getUnfinishedChangesByDatabase(databaseId).map { it.id }
                    } else emptyList()
                    if (baseHash != remoteHash) database.cacheCopyPath?.let { writeInternalRelative(it, remoteBytes) }
                    remoteDb.withTransaction {
                        syncService.markSynchronized(databaseId, remoteStat.versionToken, remoteStat.etag,
                            baseHash = remoteHash, workingHash = workingHash)
                        pending.settleConflictChanges(databaseId, ids, discardLocalChanges = false)
                    }
                    return Result.success(KeePassRemoteSyncResult(syncedDatabaseName, strings.get(R.string.keepass_sync_up_to_date)))
                }

                syncService.markUploadInProgress(databaseId, workingHash)
                workingBytes to keePassPendingChangeRepository().getUnfinishedChangesByDatabase(databaseId).map { it.id }
            }
            progress?.report(VaultSyncStep.VERIFY)
            val (workingDatabase, verifiedCredentials) = decodeDatabaseWithFallback(
                workingBytes, buildCredentials(database), "service-sync-local"
            )
            progress?.report(VaultSyncStep.UPLOAD)
            val writeResult = try {
                fileSource.writeWithSessionCheck(workingBytes, requireNotNull(remoteStat.writeVersion)) {
                    checkSyncRegistration(scope, database)
                }
            } catch (error: Exception) {
                if (isRemoteVersionConflict(error)) {
                    fileLock.withLock {
                        checkSyncRegistration(scope, database)
                        recoverWorkingCopyLocked(databaseId, scope)
                        syncService.markConflict(databaseId, KeePassSourceSafety.revisionOf(workingFile).sha256,
                            error.message ?: strings.get(R.string.keepass_sync_remote_changed))
                    }
                }
                throw error
            }
            progress?.report(VaultSyncStep.VERIFY)
            val verifiedRemote = verifyRemoteKdbxWrite(
                database = database,
                fileSource = fileSource,
                credentials = verifiedCredentials,
                expectedBytes = workingBytes,
                sourceLabel = "service-sync-upload",
                receipt = writeResult,
                decodedUpload = workingDatabase
            )
            fileLock.withLock {
                checkSyncRegistration(scope, database)
                recoverWorkingCopyLocked(databaseId, scope)
                finishVerifiedUpload(database, syncService, writeResult, verifiedRemote, pendingIds)
            }
            Result.success(KeePassRemoteSyncResult(syncedDatabaseName, strings.get(R.string.keepass_sync_complete)))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    private fun buildDiagnostics(keePassDatabase: KeePassDatabase, countOnly: Boolean = false): KeePassDatabaseDiagnostics {
        val (entries, hasRecycleBinMeta) = collectEntryContexts(keePassDatabase)
        val resolutionContext = KeePassFieldReferenceResolver.buildContext(entries.map { it.entry })
        val count = entries.count { context ->
            analyzePasswordEntry(
                entry = context.entry,
                groupPath = context.groupPath,
                groupUuid = context.groupUuid,
                isInRecycleBinByMeta = context.isInRecycleBinByMeta,
                hasRecycleBinMeta = hasRecycleBinMeta,
                resolutionContext = resolutionContext,
                countOnly = countOnly,
            ).skipReason == null
        }
        return KeePassDatabaseDiagnostics(
            entryCount = count,
            creationOptions = inferCreationOptions(keePassDatabase)
        )
    }

    suspend fun createGroup(
        databaseId: Long,
        groupName: String,
        parentPath: String? = null
    ): Result<KeePassGroupInfo> = withContext(Dispatchers.IO) {
        try {
            val normalizedName = groupName.trim()
            if (normalizedName.isBlank()) {
                throw IllegalArgumentException(strings.get(R.string.keepass_error_group_name_required))
            }
            val groupInfo = mutateDatabase(databaseId) { loaded ->
                val parentSegments = decodeKeePassPathSegments(parentPath)
                val parentPathKey = parentPath?.takeIf { it.isNotBlank() }
                val parentGroupUuid = parentPathKey?.let {
                    findGroupUuidByPath(
                        group = loaded.keePassDatabase.content.group,
                        currentPathKey = null,
                        targetPathKey = it
                    )
                } ?: loaded.keePassDatabase.content.group.uuid
                val targetPath = buildKeePassPathKey(parentPathKey, normalizedName)
                val existedBefore = findGroupUuidByPath(
                    group = loaded.keePassDatabase.content.group,
                    currentPathKey = null,
                    targetPathKey = targetPath
                ) != null
                val result = treeEditor.addGroupToPath(
                    group = loaded.keePassDatabase.content.group,
                    parentSegments = parentSegments,
                    newGroupName = normalizedName,
                    currentPathKey = ""
                )
                val changeSet = if (!existedBefore) {
                    KeePassChangeSet(
                        databaseId = loaded.database.id,
                        target = KeePassChangeTarget.GROUP,
                        operation = KeePassChangeOperation.CREATE_GROUP,
                        entryUuid = null,
                        baseFingerprint = null,
                        baseGroupPath = parentPathKey,
                        baseGroupUuid = parentGroupUuid.toString(),
                        structurePatch = KeePassStructureChangePatch(
                            sourceGroupPath = result.second.path,
                            sourceGroupUuid = result.second.uuid,
                            targetGroupPath = parentPathKey,
                            targetGroupUuid = parentGroupUuid.toString(),
                            groupName = normalizedName
                        )
                    )
                } else {
                    null
                }
                val updatedDatabase = changeSet?.let { change ->
                    KeePassChangeSetApplier().apply(loaded.keePassDatabase, change).updatedDatabase
                } ?: loaded.keePassDatabase
                MutationPlan(
                    updatedDatabase = updatedDatabase,
                    result = result.second,
                    beforeRemoteUpload = { database, workingRevision ->
                        enqueuePendingChangeSetsIfRemote(database, listOfNotNull(changeSet), workingRevision)
                    }
                )
            }
            Result.success(groupInfo)
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    suspend fun renameGroup(
        databaseId: Long,
        groupPath: String,
        newName: String
    ): Result<KeePassGroupInfo> = withContext(Dispatchers.IO) {
        try {
            val normalizedName = newName.trim()
            if (normalizedName.isBlank()) {
                throw IllegalArgumentException(strings.get(R.string.keepass_error_group_name_required))
            }
            val pathSegments = decodeKeePassPathSegments(groupPath)
            if (pathSegments.isEmpty()) {
                throw IllegalArgumentException(strings.get(R.string.keepass_error_group_path))
            }
            val groupInfo = mutateDatabase(databaseId) { loaded ->
                val targetGroupUuid = findGroupUuidByPath(
                    group = loaded.keePassDatabase.content.group,
                    currentPathKey = null,
                    targetPathKey = groupPath
                ) ?: throw IllegalArgumentException(strings.get(R.string.keepass_error_group_missing, groupPath))
                val result = treeEditor.renameGroupByPath(
                    group = loaded.keePassDatabase.content.group,
                    pathSegments = pathSegments,
                    newName = normalizedName,
                    currentPathKey = ""
                )
                val changeSet = KeePassChangeSet(
                    databaseId = loaded.database.id,
                    target = KeePassChangeTarget.GROUP,
                    operation = KeePassChangeOperation.RENAME_GROUP,
                    entryUuid = null,
                    baseFingerprint = null,
                    baseGroupPath = groupPath,
                    baseGroupUuid = targetGroupUuid.toString(),
                    structurePatch = KeePassStructureChangePatch(
                        sourceGroupPath = groupPath,
                        sourceGroupUuid = targetGroupUuid.toString(),
                        targetGroupPath = result.second.path,
                        targetGroupUuid = targetGroupUuid.toString(),
                        newGroupName = normalizedName
                    )
                )
                MutationPlan(
                    updatedDatabase = KeePassChangeSetApplier().apply(
                        loaded.keePassDatabase,
                        changeSet
                    ).updatedDatabase,
                    result = result.second,
                    beforeRemoteUpload = { database, workingRevision ->
                        enqueuePendingChangeSetsIfRemote(database, listOf(changeSet), workingRevision)
                    }
                )
            }
            Result.success(groupInfo)
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    suspend fun deleteGroup(
        databaseId: Long,
        groupPath: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val pathSegments = decodeKeePassPathSegments(groupPath)
            if (pathSegments.isEmpty()) {
                throw IllegalArgumentException(strings.get(R.string.keepass_error_group_path))
            }
            mutateDatabase(databaseId) { loaded ->
                val targetGroupUuid = findGroupUuidByPath(
                    group = loaded.keePassDatabase.content.group,
                    currentPathKey = null,
                    targetPathKey = groupPath
                ) ?: throw IllegalArgumentException(strings.get(R.string.keepass_error_group_missing, groupPath))
                val result = treeEditor.removeGroupByPath(
                    group = loaded.keePassDatabase.content.group,
                    pathSegments = pathSegments
                )
                if (!result.second) {
                    throw IllegalArgumentException(strings.get(R.string.keepass_error_group_missing, groupPath))
                }
                val changeSet = KeePassChangeSet(
                    databaseId = loaded.database.id,
                    target = KeePassChangeTarget.GROUP,
                    operation = KeePassChangeOperation.DELETE_GROUP,
                    entryUuid = null,
                    baseFingerprint = null,
                    baseGroupPath = groupPath,
                    baseGroupUuid = targetGroupUuid.toString(),
                    structurePatch = KeePassStructureChangePatch(
                        sourceGroupPath = groupPath,
                        sourceGroupUuid = targetGroupUuid.toString()
                    )
                )
                MutationPlan(
                    updatedDatabase = KeePassChangeSetApplier().apply(
                        loaded.keePassDatabase,
                        changeSet
                    ).updatedDatabase,
                    result = Unit,
                    beforeRemoteUpload = { database, workingRevision ->
                        enqueuePendingChangeSetsIfRemote(database, listOf(changeSet), workingRevision)
                    }
                )
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    suspend fun moveGroup(
        sourceDatabaseId: Long,
        groupPath: String,
        targetDatabaseId: Long,
        targetParentPath: String? = null
    ): Result<KeePassGroupInfo> = withContext(Dispatchers.IO) {
        try {
            val sourcePathSegments = decodeKeePassPathSegments(groupPath)
            if (sourcePathSegments.isEmpty()) {
                throw IllegalArgumentException(strings.get(R.string.keepass_error_group_path))
            }

            val normalizedSourcePath = groupPath.trim()
            val normalizedTargetParentPath = targetParentPath?.trim()?.takeIf { it.isNotBlank() }
            val sourceParentPath = normalizedSourcePath.substringBeforeLast('/', "")
                .ifBlank { null }
            if (sourceDatabaseId == targetDatabaseId &&
                normalizedTargetParentPath == sourceParentPath
            ) {
                val movedGroup = listGroups(sourceDatabaseId).getOrThrow()
                    .firstOrNull { it.path == normalizedSourcePath }
                    ?: throw IllegalArgumentException(strings.get(R.string.keepass_error_group_missing, groupPath))
                return@withContext Result.success(movedGroup)
            }

            if (sourceDatabaseId == targetDatabaseId &&
                !normalizedTargetParentPath.isNullOrBlank() &&
                (normalizedTargetParentPath == normalizedSourcePath ||
                    normalizedTargetParentPath.startsWith("$normalizedSourcePath/"))
            ) {
                throw IllegalArgumentException(strings.get(R.string.keepass_error_group_child))
            }

            val movedGroupInfo = withDatabaseMutationLocks(listOf(sourceDatabaseId, targetDatabaseId)) {
                try {
                    val sourceLoaded = getCachedLoadedDatabase(sourceDatabaseId) ?: loadDatabase(sourceDatabaseId)
                    val targetLoaded = if (sourceDatabaseId == targetDatabaseId) {
                        sourceLoaded
                    } else {
                        getCachedLoadedDatabase(targetDatabaseId) ?: loadDatabase(targetDatabaseId)
                    }
                    val sourceGroupUuid = findGroupUuidByPath(
                        group = sourceLoaded.keePassDatabase.content.group,
                        currentPathKey = null,
                        targetPathKey = normalizedSourcePath
                    ) ?: throw IllegalArgumentException(strings.get(R.string.keepass_error_group_missing, groupPath))
                    val sourceParentGroupUuid = sourceParentPath?.let {
                        findGroupUuidByPath(
                            group = sourceLoaded.keePassDatabase.content.group,
                            currentPathKey = null,
                            targetPathKey = it
                        )
                    } ?: sourceLoaded.keePassDatabase.content.group.uuid
                    val targetParentGroupUuid = if (sourceDatabaseId == targetDatabaseId) {
                        normalizedTargetParentPath?.let {
                            findGroupUuidByPath(
                                group = sourceLoaded.keePassDatabase.content.group,
                                currentPathKey = null,
                                targetPathKey = it
                            )
                        } ?: sourceLoaded.keePassDatabase.content.group.uuid
                    } else {
                        normalizedTargetParentPath?.let {
                            findGroupUuidByPath(
                                group = targetLoaded.keePassDatabase.content.group,
                                currentPathKey = null,
                                targetPathKey = it
                            )
                        } ?: targetLoaded.keePassDatabase.content.group.uuid
                    }

                    val extracted = treeEditor.extractGroupByPath(
                        group = sourceLoaded.keePassDatabase.content.group,
                        pathSegments = sourcePathSegments
                    )
                    if (extracted.removedGroup == null) {
                        throw IllegalArgumentException(strings.get(R.string.keepass_error_group_missing, groupPath))
                    }

                    val targetParentSegments = decodeKeePassPathSegments(normalizedTargetParentPath)
                    val groupToMove = extracted.removedGroup
                    val targetRootBeforeInsert = if (sourceDatabaseId == targetDatabaseId) {
                        extracted.updatedGroup
                    } else {
                        targetLoaded.keePassDatabase.content.group
                    }
                    val existingTargetPath = if (sourceDatabaseId == targetDatabaseId) {
                        null
                    } else {
                        findGroupPathByUuid(
                            group = targetRootBeforeInsert,
                            currentPathKey = null,
                            targetUuid = groupToMove.uuid
                        )
                    }
                    val inserted = if (existingTargetPath != null) {
                        val expectedTargetPath = buildKeePassPathKey(normalizedTargetParentPath, groupToMove.name)
                        if (existingTargetPath != expectedTargetPath) {
                            throw IllegalArgumentException(strings.get(R.string.keepass_error_group_uuid, existingTargetPath))
                        }
                        InsertedGroupResult(
                            updatedGroup = targetRootBeforeInsert,
                            groupInfo = treeEditor.buildGroupInfoFromPath(groupToMove, existingTargetPath)
                        )
                    } else {
                        treeEditor.insertGroupToPath(
                            group = targetRootBeforeInsert,
                            parentSegments = targetParentSegments,
                            groupToInsert = groupToMove,
                            currentPathKey = ""
                        )
                    }
                    val groupTreePatch = if (sourceDatabaseId == targetDatabaseId) {
                        null
                    } else {
                        buildGroupTreeChangePatch(
                            database = sourceLoaded.keePassDatabase,
                            root = groupToMove,
                            sourceRootGroupUuid = sourceGroupUuid,
                            targetParentGroupUuid = targetParentGroupUuid
                        )
                    }

                    if (sourceDatabaseId == targetDatabaseId) {
                        val moveChangeSet = KeePassChangeSet(
                            databaseId = sourceLoaded.database.id,
                            target = KeePassChangeTarget.GROUP,
                            operation = KeePassChangeOperation.MOVE_GROUP,
                            entryUuid = null,
                            baseFingerprint = null,
                            baseGroupPath = sourceParentPath,
                            baseGroupUuid = sourceParentGroupUuid.toString(),
                            structurePatch = KeePassStructureChangePatch(
                                sourceGroupPath = normalizedSourcePath,
                                sourceGroupUuid = sourceGroupUuid.toString(),
                                targetGroupPath = normalizedTargetParentPath,
                                targetGroupUuid = targetParentGroupUuid.toString(),
                                groupName = groupToMove.name
                            )
                        )
                        val updatedDatabase = KeePassChangeSetApplier().apply(
                            sourceLoaded.keePassDatabase,
                            moveChangeSet
                        ).updatedDatabase
                        writeDatabase(
                            database = sourceLoaded.database,
                            credentials = sourceLoaded.credentials,
                            keePassDatabase = updatedDatabase,
                            sourceEtag = sourceLoaded.sourceEtag,
                            sourceLastModified = sourceLoaded.sourceLastModified,
                            expectedSourceRevision = sourceLoaded.sourceRevision,
                            beforeRemoteUpload = { database, workingRevision ->
                                enqueuePendingChangeSetsIfRemote(database, listOf(moveChangeSet), workingRevision)
                            }
                        )
                    } else {
                        // Write the target first; if source cleanup fails, preserving both trees is
                        // safer than deleting source data before the target is durable. When retrying
                        // after a target-success/source-failure split, skip target insertion if the
                        // same group UUID already exists at the intended target path.
                        if (existingTargetPath == null) {
                            val createTreeChangeSet = KeePassChangeSet(
                                databaseId = targetLoaded.database.id,
                                target = KeePassChangeTarget.GROUP,
                                operation = KeePassChangeOperation.CREATE_GROUP_TREE,
                                entryUuid = null,
                                baseFingerprint = null,
                                baseGroupPath = normalizedTargetParentPath,
                                baseGroupUuid = targetParentGroupUuid.toString(),
                                structurePatch = KeePassStructureChangePatch(
                                    targetGroupPath = normalizedTargetParentPath,
                                    targetGroupUuid = targetParentGroupUuid.toString(),
                                    groupName = groupToMove.name
                                ),
                                groupTreePatch = groupTreePatch
                            )
                            val targetDatabase = KeePassChangeSetApplier().apply(
                                targetLoaded.keePassDatabase,
                                createTreeChangeSet
                            ).updatedDatabase
                            writeDatabase(
                                database = targetLoaded.database,
                                credentials = targetLoaded.credentials,
                                keePassDatabase = targetDatabase,
                                sourceEtag = targetLoaded.sourceEtag,
                                sourceLastModified = targetLoaded.sourceLastModified,
                                expectedSourceRevision = targetLoaded.sourceRevision,
                                beforeRemoteUpload = { database, workingRevision ->
                                    enqueuePendingChangeSetsIfRemote(database, listOf(createTreeChangeSet), workingRevision)
                                }
                            )
                        }
                        val deleteTreeChangeSet = KeePassChangeSet(
                            databaseId = sourceLoaded.database.id,
                            target = KeePassChangeTarget.GROUP,
                            operation = KeePassChangeOperation.DELETE_GROUP_TREE,
                            entryUuid = null,
                            baseFingerprint = null,
                            baseGroupPath = sourceParentPath,
                            baseGroupUuid = sourceParentGroupUuid.toString(),
                            structurePatch = KeePassStructureChangePatch(
                                sourceGroupPath = normalizedSourcePath,
                                sourceGroupUuid = sourceGroupUuid.toString(),
                                groupName = groupToMove.name
                            ),
                            groupTreePatch = groupTreePatch
                        )
                        val sourceDatabase = KeePassChangeSetApplier().apply(
                            sourceLoaded.keePassDatabase,
                            deleteTreeChangeSet
                        ).updatedDatabase
                        writeDatabase(
                            database = sourceLoaded.database,
                            credentials = sourceLoaded.credentials,
                            keePassDatabase = sourceDatabase,
                            sourceEtag = sourceLoaded.sourceEtag,
                            sourceLastModified = sourceLoaded.sourceLastModified,
                            expectedSourceRevision = sourceLoaded.sourceRevision,
                            beforeRemoteUpload = { database, workingRevision ->
                                enqueuePendingChangeSetsIfRemote(database, listOf(deleteTreeChangeSet), workingRevision)
                            }
                        )
                    }

                    inserted.groupInfo
                } catch (e: Exception) {
                    invalidateLoadedDatabaseCache(sourceDatabaseId)
                    if (targetDatabaseId != sourceDatabaseId) {
                        invalidateLoadedDatabaseCache(targetDatabaseId)
                    }
                    throw e
                }
            }
            Result.success(movedGroupInfo)
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    suspend fun readPasswordEntries(databaseId: Long): Result<List<KeePassEntryData>> = withContext(Dispatchers.IO) {
        try {
            val loaded = loadDatabase(databaseId)
            val database = loaded.database
            val bundle = loaded.projectionBundle.value
            val data = buildPasswordEntryData(
                databaseId = database.id,
                databaseName = database.name,
                entries = bundle.entries,
                hasRecycleBinMeta = bundle.hasRecycleBinMeta,
                resolutionContext = bundle.resolutionContext
            )
            dao.updateEntryCount(database.id, bundle.entries.size)
            Result.success(data)
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    /** A system menu may describe only the encrypted revision already opened in this main session.
     * It never opens a new vault or publishes data back into the main app's decoded cache. */
    internal suspend fun readOpenAutofillMenu(databaseId: Long, checkActive: () -> Unit): KeePassAutofillSnapshot =
        withContext(Dispatchers.IO) {
            withDatabaseMutationLocks(listOf(databaseId)) {
                checkActive()
                val opened = requireNotNull(nativeRecordCountCache.current(databaseId))
                val registration = requireNotNull(dao.getDatabaseById(databaseId))
                val cached = synchronized(loadedDatabaseCache) { loadedDatabaseCache[databaseId]?.loaded }
                openDatabaseStreamSource(registration).use { source ->
                    check(source.revision == opened.revision) { "KeePass menu source changed" }
                    checkActive()
                    val session = if (cached != null) {
                        check(cached.sourceRevision == source.revision && sameNativeSourceConfiguration(cached.database, registration))
                        if (cached.nativeSession.isInitialized()) cached.nativeSession.value
                        else KeePassNativeSessionBuilder.build(databaseId, source.revision, cached.keePassDatabase, ::buildKeePassPathKey)
                    } else {
                        // Decoded LRU eviction is not a lock. Read this exact revision for this request only.
                        val decoded = decodeDatabaseWithFallback(source, buildCredentials(registration), "autofill menu",
                            registration.resolvedActiveFilePath()).first
                        checkActive()
                        check(openDatabaseStreamSource(registration).use { it.revision } == opened.revision)
                        KeePassNativeSessionBuilder.build(databaseId, source.revision, decoded, ::buildKeePassPathKey)
                    }
                    check(session.duplicateEntryIdentities.isEmpty())
                    val menu = takagi.ru.monica.keepass.openAutofillMenu(session, checkActive)
                    checkActive()
                    check(nativeRecordCountCache.current(databaseId) == opened)
                    menu
                }
            }
        }

    internal suspend fun readAutofillSnapshot(
        databaseId: Long,
        expectedRevision: String? = null,
        checkActive: () -> Unit,
        checkEntry: () -> Unit = checkActive,
    ): Result<KeePassAutofillSnapshot> = withContext(Dispatchers.IO) {
        try {
            withDatabaseMutationLocks(listOf(databaseId)) {
                checkActive()
                var loaded = loadDatabase(databaseId)
                checkActive()
                var currentRegistration = requireNotNull(dao.getDatabaseById(databaseId))
                var actualRevision = openDatabaseStreamSource(currentRegistration).use { it.revision }
                checkActive()
                if (!sameNativeSourceConfiguration(loaded.database, currentRegistration) || actualRevision != loaded.sourceRevision) {
                    invalidateLoadedDatabaseCache(databaseId)
                    if (expectedRevision != null) error("KeePass autofill selection changed")
                    loaded = loadDatabase(databaseId)
                    checkActive()
                    currentRegistration = requireNotNull(dao.getDatabaseById(databaseId))
                    actualRevision = openDatabaseStreamSource(currentRegistration).use { it.revision }
                }
                checkActive()
                check(sameNativeSourceConfiguration(loaded.database, currentRegistration) && actualRevision == loaded.sourceRevision) {
                    "KeePass source changed during autofill read"
                }
                expectedRevision?.let { assertNativeRevision(it, loaded.sourceRevision.sha256) }
                val session = loaded.nativeSession.value
                check(session.duplicateEntryIdentities.isEmpty()) { "Ambiguous native autofill identity" }
                val bundle = loaded.projectionBundle.value
                // Use the same password classification without emitting group/field diagnostic samples.
                val entries = bundle.entries.mapNotNull { node ->
                    checkEntry()
                    analyzePasswordEntry(node.entry, node.groupPath, node.groupUuid,
                        node.isInRecycleBinByMeta, bundle.hasRecycleBinMeta, bundle.resolutionContext).data?.copy(
                        monicaPresentation = takagi.ru.monica.keepass.KeePassMonicaPasswordStore.UI_FIELDS
                            .filter { name -> node.entry.fields.keys.any { it.equals(name, true) } }
                            .associateWith { name -> getFieldValueIgnoreCase(node.entry, bundle.resolutionContext, name) },
                    )
                }
                val groups = session.groupNodes.filterNot { it.isInRecycleBin }
                    .mapNotNull { it.legacyPath }.distinct()
                checkActive()
                if (expectedRevision != null) {
                    val latestRegistration = requireNotNull(dao.getDatabaseById(databaseId))
                    check(sameNativeSourceConfiguration(loaded.database, latestRegistration) &&
                        openDatabaseStreamSource(latestRegistration).use { it.revision } == loaded.sourceRevision) {
                        "KeePass source changed before autofill selection"
                    }
                    checkActive()
                }
                Result.success(KeePassAutofillSnapshot(loaded.sourceRevision, entries, groups))
            }
        } catch (cancelled: CancellationException) {
            invalidateLoadedDatabaseCache(databaseId)
            throw cancelled
        } catch (error: Exception) {
            // A slow decoder must not republish its cache after the requesting scope was revoked.
            invalidateLoadedDatabaseCache(databaseId)
            Result.failure(error)
        }
    }

    internal suspend fun patchAutofillUriBinding(
        databaseId: Long,
        entryUuid: UUID,
        expectedRevision: String,
        website: String?,
        appPackageName: String?,
        appName: String?,
        checkActive: () -> Unit,
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            checkActive()
            mutateDatabase(databaseId, checkWriteAuthorization = checkActive, verifySourceBeforeWrite = true) { loaded ->
                checkActive()
                assertNativeRevision(expectedRevision, loaded.nativeSession.value.revisionToken, entryUuid)
                // Autofill requests cannot own a remote working-copy commit plus its pending-upload
                // bookkeeping after cancellation. Normal filling remains read-only and supported.
                check(!loaded.database.isRemoteSource()) { "Remote KeePass URI binding requires native editing" }
                accessPolicy.requireWritable(databaseId)
                val node = requireUniqueNativeEntry(loaded.nativeSession.value, entryUuid)
                check(!node.isInRecycleBin) { "KeePass autofill entry was deleted" }
                val entry = node.entry
                check(!entry.fields["MonicaIsArchived"]?.content.equals("true", true)) { "KeePass autofill entry was archived" }
                val replacements = linkedMapOf<String, EntryValue>()
                fun replace(value: String?, vararg names: String) {
                    if (value == null) return
                    val existingName = names.firstNotNullOfOrNull { alias -> entry.fields.keys.firstOrNull { it.equals(alias, true) } }
                    val name = existingName ?: names.first()
                    val previous = entry.fields[name]
                    previous?.content?.let { raw ->
                        check(KeePassFieldReferenceResolver.resolveValue(raw, entry,
                            loaded.projectionBundle.value.resolutionContext) == raw) {
                            "Referenced KeePass binding fields require native editing"
                        }
                    }
                    replacements[name] = if (previous is EntryValue.Encrypted) EntryValue.Encrypted(EncryptedValue.fromString(value))
                        else EntryValue.Plain(value)
                }
                replace(website, "URL")
                replace(appPackageName, FIELD_APP_PACKAGE_NAME, "AppPackageName", "MonicaAppPackageName", "AndroidAppPackageName", "PackageName")
                replace(appName, FIELD_APP_NAME, "AppName", "MonicaAppName", "Application", "Application Name")
                require(replacements.isNotEmpty()) { "No URI binding changes" }
                val patch = KeePassEntryFieldPatch.fromEntryFields(
                    EntryFields.of(*replacements.toList().toTypedArray()), removeManagedField = { false }
                )
                val changeSet = KeePassChangeSet(
                    databaseId = databaseId, target = KeePassChangeTarget.UNKNOWN_ENTRY,
                    operation = KeePassChangeOperation.FIELD_PATCH, entryUuid = entryUuid.toString(),
                    baseFingerprint = KeePassEntryFingerprint.build(entry),
                    fieldPatch = patch.toChangePatch(KeePassManagedFieldScope.EXPLICIT_ONLY, entry),
                )
                MutationPlan(
                    updatedDatabase = KeePassChangeSetApplier().apply(loaded.keePassDatabase, changeSet).updatedDatabase,
                    result = true,
                    beforeRemoteUpload = { registration, revision ->
                        checkActive()
                        enqueuePendingChangeSetsIfRemote(registration, listOf(changeSet), revision)
                    },
                )
            }.let { Result.success(it) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    /** A snapshot must not update Room after a newer native mutation has committed. */
    internal suspend fun applyCurrentProjection(
        databaseId: Long,
        revisionToken: String,
        apply: suspend () -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        withDatabaseMutationLocks(listOf(databaseId)) {
            val loaded = loadDatabase(databaseId)
            if (loaded.nativeSession.value.revisionToken != revisionToken) {
                return@withDatabaseMutationLocks false
            }
            // External document providers have no reliable mtime signature. Check the file,
            // too, so the 60-second session cache cannot publish another process's old data.
            if (loaded.database.resolvedActiveStorageLocation() == KeePassStorageLocation.EXTERNAL) {
                val current = openExternalInputStream(Uri.parse(loaded.database.resolvedActiveFilePath()))
                    ?.use(KeePassSourceSafety::revisionOf)
                if (current != loaded.sourceRevision) {
                    invalidateLoadedDatabaseCache(databaseId)
                    return@withDatabaseMutationLocks false
                }
            }
            apply()
            true
        }
    }

    suspend fun loadWorkspace(
        databaseId: Long,
        includeRecycleBinGroups: Boolean = false,
        allowedSecureItemTypes: Set<ItemType>? = null,
        includePasskeys: Boolean = false,
    ): Result<KeePassWorkspaceSnapshot> = withContext(Dispatchers.IO) {
        try {
            val loaded = loadDatabase(databaseId)
            Result.success(buildWorkspace(loaded, includeRecycleBinGroups, allowedSecureItemTypes, includePasskeys))
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    /** Resolve the registration/source once; both presentations then use that immutable revision. */
    internal suspend fun loadMonicaWorkspace(
        databaseId: Long,
        previousBrowser: KeePassNativeBrowserSnapshot? = null,
        previousPasswords: KeePassMonicaPasswordProjection? = null,
    ): Result<KeePassMonicaWorkspaceRead> = withContext(Dispatchers.IO) {
        try {
            val loaded = loadDatabase(databaseId)
            val browser = loaded.nativeBrowser.value
            if (browser === previousBrowser) {
                Result.success(KeePassMonicaWorkspaceRead(browser, null))
            } else {
                val projection = buildMonicaPasswordProjection(loaded, previousPasswords)
                Result.success(KeePassMonicaWorkspaceRead(browser,
                    buildWorkspace(loaded, false, null, true, projection.passwords), projection))
            }
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    private fun buildMonicaPasswordProjection(
        loaded: LoadedDatabase,
        previous: KeePassMonicaPasswordProjection?,
    ): KeePassMonicaPasswordProjection {
        val bundle = loaded.projectionBundle.value
        val contexts = bundle.entries
        val resolutionContext = bundle.resolutionContext
        // REF targets can be found by UUID or by matching another field. Until a
        // dependency index exists, either revision containing REF requires a full
        // projection. Object identity also makes external reloads rebuild safely.
        val reusable = previous?.takeIf {
            it.databaseId == loaded.database.id && !it.hasReferences && resolutionContext == null &&
                it.hasRecycleBinMeta == bundle.hasRecycleBinMeta &&
                it.contexts.map { source -> source.entry.uuid }.toSet().size == it.contexts.size &&
                contexts.map { source -> source.entry.uuid }.toSet().size == contexts.size
        }
        if (reusable == null) {
            return KeePassMonicaPasswordProjection(loaded.database.id, contexts,
                buildPasswordEntryData(loaded.database.id, loaded.database.name, contexts,
                    bundle.hasRecycleBinMeta, resolutionContext),
                bundle.hasRecycleBinMeta, resolutionContext != null)
        }
        val oldContexts = reusable.contexts.associateBy { it.entry.uuid }
        val oldPasswords = reusable.passwords.associateBy { it.entryUuid }
        val reused = contexts.mapNotNull { current ->
            val old = oldContexts[current.entry.uuid]
            oldPasswords[current.entry.uuid.toString()]?.takeIf {
                old != null && old.entry === current.entry && old.groupPath == current.groupPath &&
                    old.groupUuid == current.groupUuid && old.isInRecycleBinByMeta == current.isInRecycleBinByMeta
            }?.let { current.entry.uuid to it }
        }.toMap()
        val changed = buildPasswordEntryData(
            databaseId = loaded.database.id,
            databaseName = loaded.database.name,
            entries = contexts.filterNot { it.entry.uuid in reused },
            hasRecycleBinMeta = bundle.hasRecycleBinMeta,
            resolutionContext = resolutionContext,
        ).associateBy { it.entryUuid }
        val passwords = contexts.mapNotNull { reused[it.entry.uuid] ?: changed[it.entry.uuid.toString()] }
        return KeePassMonicaPasswordProjection(loaded.database.id, contexts, passwords,
            bundle.hasRecycleBinMeta, resolutionContext != null)
    }

    private suspend fun buildWorkspace(
        loaded: LoadedDatabase,
        includeRecycleBinGroups: Boolean,
        allowedSecureItemTypes: Set<ItemType>?,
        includePasskeys: Boolean,
        projectedPasswords: List<KeePassEntryData>? = null,
    ): KeePassWorkspaceSnapshot {
        val database = loaded.database
        val databaseId = database.id
        val bundle = loaded.projectionBundle.value
        val passwords = projectedPasswords ?: buildPasswordEntryData(
            databaseId = databaseId,
            databaseName = database.name,
            entries = bundle.entries,
            hasRecycleBinMeta = bundle.hasRecycleBinMeta,
            resolutionContext = bundle.resolutionContext,
        )
        val secureItems = mutableListOf<KeePassSecureItemData>()
        bundle.entries.forEach { context ->
            entryToSecureItemData(
                entry = context.entry,
                keePassDatabase = loaded.keePassDatabase,
                databaseId = databaseId,
                groupPath = context.groupPath,
                groupUuid = context.groupUuid,
                isInRecycleBinByMeta = context.isInRecycleBinByMeta,
                hasRecycleBinMeta = bundle.hasRecycleBinMeta,
                allowedTypes = allowedSecureItemTypes,
                resolutionContext = bundle.resolutionContext,
            )?.let(secureItems::add)
        }
        dao.updateEntryCount(databaseId, bundle.entries.size)
        return KeePassWorkspaceSnapshot(
            passwords = passwords,
            secureItems = secureItems,
            groups = bundle.groups(includeRecycleBinGroups),
            passkeys = if (!includePasskeys) emptyList() else bundle.entries.filterNot { it.isInRecycleBinByMeta }.mapNotNull { entry ->
                entryToPasskey(entry.entry, databaseId, entry.groupPath, entry.groupUuid, bundle.resolutionContext)
                    ?.let { entry.entry.uuid to it }
            },
            sessionRevision = bundle.revisionToken,
        )
    }

    suspend fun listGroups(
        databaseId: Long,
        includeRecycleBin: Boolean = false
    ): Result<List<KeePassGroupInfo>> = withContext(Dispatchers.IO) {
        try {
            val bundle = loadDatabase(databaseId).projectionBundle.value
            Result.success(bundle.groups(includeRecycleBin))
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    suspend fun addOrUpdatePasswordEntries(
        databaseId: Long,
        entries: List<PasswordEntry>,
        resolvePassword: (PasswordEntry) -> String,
        forceSyncWrite: Boolean = false,
        customFieldsByEntryId: Map<Long, List<KeePassCustomFieldData>> = emptyMap(),
        customFieldsByPosition: List<List<KeePassCustomFieldData>>? = null
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val addedCount = mutateDatabase(
                databaseId = databaseId,
                forceSyncWrite = forceSyncWrite
            ) { loaded ->
                var updatedDatabase = loaded.keePassDatabase
                var addedCount = 0
                val pendingChangeSets = mutableListOf<KeePassChangeSet>()
                entries.forEachIndexed { index, entry ->
                    val plainPassword = resolvePassword(entry)
                    // id 键优先（保留 id 的移动/导入路径）；id 归零的复制副本按位置对齐取字段。
                    val customFields = customFieldsByEntryId[entry.id].orEmpty()
                        .ifEmpty { customFieldsByPosition?.getOrNull(index).orEmpty() }
                    val updateResult = updateEntry(
                        keePassDatabase = updatedDatabase,
                        databaseId = loaded.database.id,
                        entry = entry,
                        plainPassword = plainPassword,
                        customFields = customFields
                    )
                    pendingChangeSets += updateResult.changeSets
                    if (updateResult.changed) {
                        updatedDatabase = updateResult.database
                    } else {
                        val newEntry = buildEntry(entry, plainPassword, customFields)
                        buildCreateEntryChangeSet(
                            database = updatedDatabase,
                            databaseId = loaded.database.id,
                            target = KeePassChangeTarget.PASSWORD,
                            entry = newEntry,
                            targetGroupPath = entry.keepassGroupPath
                        )?.let { pendingChangeSets += it }
                        val updatedRoot = treeEditor.addEntryToGroupPath(
                            rootGroup = updatedDatabase.content.group,
                            groupPath = entry.keepassGroupPath,
                            entry = newEntry
                        )
                        updatedDatabase = updatedDatabase.modifyParentGroup { updatedRoot }
                        addedCount++
                    }
                }
                MutationPlan(
                    updatedDatabase = updatedDatabase,
                    result = addedCount,
                    beforeRemoteUpload = { database, workingRevision ->
                        enqueuePendingChangeSetsIfRemote(database, pendingChangeSets, workingRevision)
                    },
                    afterWrite = { database, writtenDatabase ->
                        dao.updateEntryCount(database.id, countEntries(writtenDatabase.content.group))
                    }
                )
            }
            Result.success(addedCount)
        } catch (e: Exception) {
            Result.failure(logMutationFailure("addOrUpdatePasswordEntries", databaseId, e))
        }
    }

    suspend fun updatePasswordEntry(
        databaseId: Long,
        entry: PasswordEntry,
        resolvePassword: (PasswordEntry) -> String,
        customFields: List<KeePassCustomFieldData> = emptyList()
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            mutateDatabase(databaseId) { loaded ->
                val plainPassword = resolvePassword(entry)
                val updateResult = updateEntry(
                    keePassDatabase = loaded.keePassDatabase,
                    databaseId = loaded.database.id,
                    entry = entry,
                    plainPassword = plainPassword,
                    customFields = customFields
                )
                val pendingChangeSets = updateResult.changeSets.toMutableList()
                val updatedDatabase = if (updateResult.changed) updateResult.database else {
                    val newEntry = buildEntry(entry, plainPassword, customFields)
                    buildCreateEntryChangeSet(
                        database = loaded.keePassDatabase,
                        databaseId = loaded.database.id,
                        target = KeePassChangeTarget.PASSWORD,
                        entry = newEntry,
                        targetGroupPath = entry.keepassGroupPath
                    )?.let { pendingChangeSets += it }
                    val updatedRoot = treeEditor.addEntryToGroupPath(
                        rootGroup = loaded.keePassDatabase.content.group,
                        groupPath = entry.keepassGroupPath,
                        entry = newEntry
                    )
                    loaded.keePassDatabase.modifyParentGroup { updatedRoot }
                }
                MutationPlan(
                    updatedDatabase = updatedDatabase,
                    result = Unit,
                    beforeRemoteUpload = { database, workingRevision ->
                        enqueuePendingChangeSetsIfRemote(database, pendingChangeSets, workingRevision)
                    }
                )
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    internal suspend fun readNativeDatabaseSettings(
        databaseId: Long
    ): Result<KeePassDatabaseSettingsSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val loaded = getCachedLoadedDatabase(databaseId) ?: loadDatabase(databaseId)
            KeePassDatabaseSettingsEditor.snapshot(
                databaseId = databaseId,
                database = loaded.keePassDatabase,
                readOnly = accessPolicy.isReadOnly(databaseId)
            )
        }.fold(
            onSuccess = { Result.success(it) },
            onFailure = { Result.failure(normalizeError(it)) }
        )
    }

    internal suspend fun updateNativeDatabaseSettings(
        databaseId: Long,
        update: KeePassDatabaseSettingsUpdate
    ): Result<KeePassDatabaseSettingsSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val readOnly = accessPolicy.isReadOnly(databaseId)
            val snapshot = mutateDatabase(databaseId) { loaded ->
                val updated = KeePassDatabaseSettingsEditor.apply(
                    database = loaded.keePassDatabase,
                    update = update
                )
                MutationPlan(
                    updatedDatabase = updated,
                    result = KeePassDatabaseSettingsEditor.snapshot(
                        databaseId = databaseId,
                        database = updated,
                        readOnly = readOnly
                    ),
                    afterWrite = { registration, writtenDatabase ->
                        updateStoredDatabaseMetadata(registration, writtenDatabase)
                    }
                )
            }
            invalidateLoadedDatabaseCache(databaseId)
            snapshot
        }.fold(
            onSuccess = { Result.success(it) },
            onFailure = { Result.failure(normalizeError(it)) }
        )
    }

    internal suspend fun changeMasterCredentials(
        databaseId: Long,
        newPassword: String,
        keyFileMode: KeePassKeyFileChangeMode,
        replacementKeyFileUri: Uri? = null,
        keepInternalKeyFileCopy: Boolean = false
    ): Result<KeePassMasterCredentialChangeResult> = withContext(Dispatchers.IO) {
        runCatching {
            withDatabaseMutationLocks(listOf(databaseId)) {
                val loaded = getCachedLoadedDatabase(databaseId) ?: loadDatabase(databaseId)
                accessPolicy.requireWritable(databaseId)
                val registration = loaded.database
                val keyFileBytes = when (keyFileMode) {
                    KeePassKeyFileChangeMode.KEEP_CURRENT -> keyFileStore.read(registration)
                    KeePassKeyFileChangeMode.REMOVE -> null
                    KeePassKeyFileChangeMode.REPLACE -> {
                        val uri = requireNotNull(replacementKeyFileUri) {
                            "Replacement key file is required"
                        }
                        readKeyFileBytes(uri)
                    }
                }
                require(newPassword.isNotBlank() || keyFileBytes != null) {
                    "A master password or key file is required"
                }

                val keyFileName = when (keyFileMode) {
                    KeePassKeyFileChangeMode.KEEP_CURRENT -> registration.keyFileName
                    KeePassKeyFileChangeMode.REMOVE -> null
                    KeePassKeyFileChangeMode.REPLACE -> replacementKeyFileUri
                        ?.lastPathSegment
                        ?.substringAfterLast('/')
                        ?.takeIf { it.isNotBlank() }
                        ?: "keyfile"
                }
                val transitionCopy = credentialTransitionStore.prepare(
                    databaseId = databaseId,
                    password = newPassword,
                    keyFileBytes = keyFileBytes,
                    keyFileName = keyFileName
                )
                var writeMayHaveChangedSource = false
                try {
                    val newCredentials = buildExactCredentials(newPassword, keyFileBytes)
                    val updatedDatabase = KeePassDatabaseCredentialEditor.replace(
                        database = loaded.keePassDatabase,
                        credentials = newCredentials
                    )

                    // Credential changes use a stricter verification path than normal edits:
                    // encode and reopen in memory before touching either local or remote bytes.
                    val previewBytes = encodeDatabase(updatedDatabase)
                    decodeDatabase(
                        bytes = previewBytes,
                        credentials = newCredentials,
                        sourceName = registration.resolvedActiveFilePath()
                    )

                    writeMayHaveChangedSource = true
                    writeDatabase(
                        database = registration,
                        credentials = newCredentials,
                        keePassDatabase = updatedDatabase,
                        sourceEtag = loaded.sourceEtag,
                        sourceLastModified = loaded.sourceLastModified,
                        expectedSourceRevision = loaded.sourceRevision
                    )

                    val retainedKeyFile = when (keyFileMode) {
                        KeePassKeyFileChangeMode.KEEP_CURRENT -> {
                            if (registration.keyFileInternalPath.isNullOrBlank() &&
                                keepInternalKeyFileCopy &&
                                transitionCopy != null
                            ) {
                                transitionCopy
                            } else {
                                null
                            }
                        }
                        KeePassKeyFileChangeMode.REMOVE -> null
                        KeePassKeyFileChangeMode.REPLACE -> transitionCopy
                            ?.takeIf { keepInternalKeyFileCopy }
                    }
                    replacementKeyFileUri?.let { uri ->
                        context.contentResolver.persistKeePassKeyFileReadPermission(uri)
                    }
                    val options = inferCreationOptions(updatedDatabase)
                    val updatedRegistration = registration.copy(
                        encryptedPassword = newPassword
                            .takeIf { it.isNotEmpty() }
                            ?.let(securityManager::encryptData),
                        keyFileUri = when (keyFileMode) {
                            KeePassKeyFileChangeMode.KEEP_CURRENT -> registration.keyFileUri
                            KeePassKeyFileChangeMode.REMOVE -> null
                            KeePassKeyFileChangeMode.REPLACE -> replacementKeyFileUri?.toString()
                        },
                        keyFileInternalPath = when (keyFileMode) {
                            KeePassKeyFileChangeMode.KEEP_CURRENT ->
                                registration.keyFileInternalPath ?: retainedKeyFile?.relativePath
                            KeePassKeyFileChangeMode.REMOVE -> null
                            KeePassKeyFileChangeMode.REPLACE -> retainedKeyFile?.relativePath
                        },
                        keyFileName = when (keyFileMode) {
                            KeePassKeyFileChangeMode.KEEP_CURRENT ->
                                registration.keyFileName ?: retainedKeyFile?.fileName
                            KeePassKeyFileChangeMode.REMOVE -> null
                            KeePassKeyFileChangeMode.REPLACE -> keyFileName
                        },
                        keyFileFingerprint = keyFileBytes?.let(KeePassKeyFileStore::fingerprint),
                        entryCount = countEntries(updatedDatabase.content.group),
                        kdbxMajorVersion = options.formatVersion.majorVersion,
                        cipherAlgorithm = options.cipherAlgorithm.name,
                        kdfAlgorithm = options.kdfAlgorithm.name,
                        kdfTransformRounds = options.transformRounds,
                        kdfMemoryBytes = options.memoryBytes,
                        kdfParallelism = options.parallelism,
                        lastAccessedAt = System.currentTimeMillis()
                    )
                    dao.updateDatabase(updatedRegistration)
                    credentialTransitionStore.clear(databaseId)
                    invalidateLoadedDatabaseCache(databaseId)

                    cleanupUnreferencedInternalKeyFile(
                        registration.keyFileInternalPath,
                        retainedPath = updatedRegistration.keyFileInternalPath,
                        databaseId = databaseId
                    )
                    cleanupUnreferencedInternalKeyFile(
                        transitionCopy?.relativePath,
                        retainedPath = updatedRegistration.keyFileInternalPath,
                        databaseId = databaseId
                    )

                    KeePassMasterCredentialChangeResult(
                        settings = KeePassDatabaseSettingsEditor.snapshot(
                            databaseId = databaseId,
                            database = updatedDatabase,
                            readOnly = false
                        ),
                        retainedInternalKeyFile = !updatedRegistration.keyFileInternalPath.isNullOrBlank()
                    )
                } catch (error: Throwable) {
                    // Before writeDatabase starts, the original source is known to be untouched.
                    // Once writing starts, retain the encrypted transition fallback because the
                    // local or remote source may already contain the new master key.
                    if (!writeMayHaveChangedSource) {
                        credentialTransitionStore.clear(databaseId)
                        cleanupUnreferencedInternalKeyFile(
                            transitionCopy?.relativePath,
                            retainedPath = registration.keyFileInternalPath,
                            databaseId = databaseId
                        )
                    }
                    throw error
                }
            }
        }.fold(
            onSuccess = { Result.success(it) },
            onFailure = { Result.failure(normalizeError(it)) }
        )
    }

    internal suspend fun openNativeSession(databaseId: Long): Result<KeePassNativeSession> = withContext(Dispatchers.IO) {
        try {
            Result.success(loadDatabase(databaseId).nativeSession.value)
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    internal suspend fun openNativeBrowser(
        databaseId: Long,
        includePasswordMembership: Boolean = false,
    ): Result<KeePassNativeBrowserSnapshot> =
        withContext(Dispatchers.IO) {
            try {
                val loaded = loadDatabase(databaseId)
                val browser = loaded.nativeBrowser.value
                if (!includePasswordMembership) Result.success(browser) else {
                    val bundle = loaded.projectionBundle.value
                    val uuids = buildPasswordEntryData(
                        databaseId = loaded.database.id,
                        databaseName = loaded.database.name,
                        entries = bundle.entries,
                        hasRecycleBinMeta = bundle.hasRecycleBinMeta,
                        resolutionContext = bundle.resolutionContext,
                    ).filterNot { it.isInRecycleBin }.mapTo(hashSetOf()) { UUID.fromString(it.entryUuid) }
                    Result.success(browser.copy(passwordEntryUuids = uuids))
                }
            } catch (e: Exception) {
                Result.failure(normalizeError(e))
            }
        }

    internal suspend fun searchNativeEntries(
        databaseId: Long,
        options: KeePassNativeSearchOptions,
        now: Instant = Instant.now()
    ): Result<KeePassNativeSearchResult> = withContext(Dispatchers.IO) {
        try {
            val browser = loadDatabase(databaseId).nativeBrowser.value
            Result.success(KeePassNativeSearch.search(browser, options, now))
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    internal suspend fun replaceNativeEntryFields(
        databaseId: Long,
        entryUuid: UUID,
        fields: List<KeePassFieldChange>,
        expectedRevisionToken: String
    ): Result<KeePassNativeEntryRecord> = applyNativeEntryChange(
        databaseId = databaseId,
        entryUuid = entryUuid,
        expectedRevisionToken = expectedRevisionToken
    ) { current ->
        KeePassChangeSet(
            databaseId = databaseId,
            target = KeePassChangeTarget.UNKNOWN_ENTRY,
            operation = KeePassChangeOperation.FIELD_PATCH,
            entryUuid = entryUuid.toString(),
            baseFingerprint = KeePassEntryFingerprint.build(current),
            fieldPatch = KeePassFieldChangePatch(
                managedScope = KeePassManagedFieldScope.EXPLICIT_ONLY,
                replacementFields = fields,
                baseFields = current.fields.map { (name, value) ->
                    takagi.ru.monica.keepass.KeePassFieldBaseValue(
                        name = name,
                        value = runCatching { value.content }.getOrDefault(""),
                        protected = value is EntryValue.Encrypted
                    )
                },
                replaceAllFields = true
            )
        )
    }

    internal suspend fun replaceNativeEntryFieldsAndPresentation(
        databaseId: Long,
        entryUuid: UUID,
        fields: List<KeePassFieldChange>,
        presentation: KeePassNativeEntryPresentationUpdate,
        expectedRevisionToken: String,
    ): Result<KeePassNativeEntryRecord> = applyNativeEntryChange(
        databaseId = databaseId,
        entryUuid = entryUuid,
        expectedRevisionToken = expectedRevisionToken,
    ) { current ->
        buildNativeEntryEditChangeSet(databaseId, entryUuid, current, fields, presentation)
    }

    private fun buildNativeEntryEditChangeSet(
        databaseId: Long,
        entryUuid: UUID,
        current: Entry,
        fields: List<KeePassFieldChange>,
        presentation: KeePassNativeEntryPresentationUpdate,
    ): KeePassChangeSet {
        val generatedIcon = presentation.customIcon?.let { payload ->
            val (uuid, icon) = KeePassCustomIconEditor.newIcon(
                bytes = payload.bytes,
                name = payload.name.orEmpty(),
            )
            KeePassCustomIconPoolItemPatch(
                uuid = uuid.toString(),
                dataBase64 = Base64.encodeToString(icon.data, Base64.NO_WRAP),
                name = icon.name,
                lastModifiedEpochMillis = icon.lastModified?.toEpochMilli(),
            ) to uuid
        }
        val selectedUuid = presentation.customIconUuid ?: generatedIcon?.second
        return KeePassChangeSet(
            databaseId = databaseId,
            target = KeePassChangeTarget.UNKNOWN_ENTRY,
            operation = KeePassChangeOperation.ENTRY_EDIT_PATCH,
            entryUuid = entryUuid.toString(),
            baseFingerprint = KeePassEntryFingerprint.build(current),
            fieldPatch = KeePassFieldChangePatch(
                managedScope = KeePassManagedFieldScope.EXPLICIT_ONLY,
                replacementFields = fields,
                baseFields = current.fields.map { (name, value) ->
                    takagi.ru.monica.keepass.KeePassFieldBaseValue(
                        name = name,
                        value = runCatching { value.content }.getOrDefault(""),
                        protected = value is EntryValue.Encrypted,
                    )
                },
                replaceAllFields = true,
            ),
            entryPresentationPatch = KeePassEntryPresentationPatch(
                predefinedIconName = presentation.predefinedIcon?.name,
                customIconUuid = selectedUuid?.toString(),
                clearCustomIcon = presentation.clearCustomIcon,
                customIcon = generatedIcon?.first,
                removeCustomIconUuid = presentation.removeCustomIconUuid?.toString(),
                basePresentationSignature = KeePassEntryFingerprint.buildPresentation(current),
                autoType = presentation.autoType,
                tags = presentation.tags,
                expires = presentation.expires,
                expiryTimeEpochMillis = presentation.expiryTime?.toEpochMilli(),
                basePropertiesSignature = if (presentation.tags != null || presentation.expires != null || presentation.expiryTime != null) {
                    KeePassEntryFingerprint.buildProperties(current)
                } else null,
            ),
        )
    }

    /** Stages the entire editor draft before the single file write, including every attachment. */
    internal suspend fun saveNativeEntryDraft(
        databaseId: Long,
        entryUuid: UUID?,
        parentGroupUuid: UUID?,
        fields: List<KeePassFieldChange>,
        presentation: KeePassNativeEntryPresentationUpdate?,
        sourceUris: List<Uri>,
        expectedRevisionToken: String,
    ): Result<KeePassNativeEntryRecord> = withContext(Dispatchers.IO) {
        try {
            validateNativeFieldNames(fields)
            val attachments = readNativeAttachmentPayloads(sourceUris)
            val savedUuid = entryUuid ?: UUID.randomUUID()
            mutateDatabase(databaseId) { loaded ->
                assertNativeRevision(expectedRevisionToken, loaded.nativeSession.value.revisionToken, entryUuid)
                val original = entryUuid?.let { requireUniqueNativeEntry(loaded.nativeSession.value, it).entry }
                val parent = if (original == null) {
                    requireUniqueNativeGroup(loaded.nativeSession.value, requireNotNull(parentGroupUuid))
                } else null
                requirePreflightAllowed(KeePassWritePreflight.evaluateRuntime(
                    currentDatabaseBytes = loaded.sourceRevision.sizeBytes,
                    incomingPayloadBytes = attachments.sumOf { it.bytes.size.toLong() } +
                        (presentation?.customIcon?.bytes?.size?.toLong() ?: 0L),
                ))
                var staged = if (original == null) {
                    KeePassNativeManagement.createEntry(
                        loaded.keePassDatabase, requireNotNull(parentGroupUuid),
                        fields.map { field -> field.name to if (field.protected) {
                            EntryValue.Encrypted(EncryptedValue.fromString(field.value))
                        } else EntryValue.Plain(field.value) }, savedUuid,
                    )
                } else loaded.keePassDatabase
                val current = requireNotNull(findEntryByUuid(staged.content.group, savedUuid))
                val edit = buildNativeEntryEditChangeSet(
                    databaseId, savedUuid, current, fields, presentation ?: KeePassNativeEntryPresentationUpdate(),
                )
                val applier = KeePassChangeSetApplier()
                staged = applier.apply(staged, edit).updatedDatabase
                val changes = mutableListOf(edit)
                attachments.forEach { payload ->
                    val binary = BinaryData.Uncompressed(false, payload.bytes).toCompressed()
                    val change = KeePassChangeSet(
                        databaseId = databaseId,
                        target = KeePassChangeTarget.UNKNOWN_ENTRY,
                        operation = KeePassChangeOperation.ADD_ATTACHMENT,
                        entryUuid = savedUuid.toString(),
                        baseFingerprint = KeePassEntryFingerprint.build(requireNotNull(findEntryByUuid(staged.content.group, savedUuid))),
                        attachmentPatch = KeePassAttachmentChangePatch(
                            fileName = payload.fileName,
                            binaryHash = binary.hash.hex(),
                            contentBase64 = Base64.encodeToString(payload.bytes, Base64.NO_WRAP),
                        ),
                    )
                    staged = applier.apply(staged, change).updatedDatabase
                    changes += change
                }
                val finalEntry = requireNotNull(findEntryByUuid(staged.content.group, savedUuid))
                val committedEntry = if (original == null) finalEntry.copy(history = emptyList()) else {
                    nativeMutation.editEntry(original, staged.content.meta, staged.binaries) {
                        finalEntry.copy(history = original.history, times = finalEntry.times?.copy(
                            lastModificationTime = original.times?.lastModificationTime,
                            lastAccessTime = original.times?.lastAccessTime,
                            usageCount = original.times?.usageCount ?: 0,
                        ))
                    }
                }
                staged = staged.modifyParentGroup { treeEditor.updateEntryInGroup(this, savedUuid, committedEntry) }
                val pendingChanges = if (original == null) listOf(requireNotNull(buildCreateEntryChangeSet(
                    staged, databaseId, KeePassChangeTarget.UNKNOWN_ENTRY, committedEntry,
                    parent?.legacyPath, parentGroupUuid,
                ))) else changes
                MutationPlan(
                    updatedDatabase = staged,
                    result = Unit,
                    beforeRemoteUpload = { database, revision ->
                        enqueuePendingChangeSetsIfRemote(database, pendingChanges, revision)
                    },
                )
            }
            Result.success(loadUniqueNativeEntryRecord(databaseId, savedUuid))
        } catch (error: OutOfMemoryError) {
            Result.failure(error)
        } catch (error: Exception) {
            Result.failure(normalizeError(error))
        }
    }

    /** Use the ordinary Monica form while retaining fields outside its editable projection. */
    internal fun buildMonicaPasswordFields(
        original: KeePassNativeEntryRecord?,
        row: PasswordEntry,
        previousCustomFieldNames: Set<String>,
        customFields: List<KeePassCustomFieldData>,
        ssoRefUuid: String? = null,
        boundNoteUuid: String? = null,
    ): List<KeePassFieldChange> =
        passwordEntryWriter.buildMonicaPasswordFields(original, row, previousCustomFieldNames, customFields, ssoRefUuid, boundNoteUuid)

    /** Commit an ordinary Monica editor's credentials together through the original UUID model. */
    internal suspend fun saveMonicaPasswordDrafts(
        databaseId: Long,
        drafts: List<takagi.ru.monica.keepass.KeePassMonicaPasswordDraft>,
        removedUuids: Set<UUID>,
        expectedRevisionToken: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            require(drafts.isNotEmpty())
            require(drafts.map { it.uuid }.distinct().size == drafts.size)
            require(drafts.none { it.uuid in removedUuids }) { "An edited credential cannot also be removed" }
            drafts.forEach { validateNativeFieldNames(it.fields) }
            mutateDatabase(databaseId, deferRemoteUpload = true) { loaded ->
                assertNativeRevision(expectedRevisionToken, loaded.nativeSession.value.revisionToken)
                removedUuids.forEach { requireUniqueNativeEntry(loaded.nativeSession.value, it) }
                var staged = loaded.keePassDatabase
                val applier = KeePassChangeSetApplier()
                val pending = mutableListOf<KeePassChangeSet>()
                drafts.forEach { draft ->
                    requireUniqueNativeGroup(loaded.nativeSession.value, draft.parentGroupUuid)
                    val original = if (draft.existing) requireUniqueNativeEntry(loaded.nativeSession.value, draft.uuid).entry else null
                    if (original == null) {
                        check(findEntryByUuid(staged.content.group, draft.uuid) == null)
                        staged = KeePassNativeManagement.createEntry(staged, draft.parentGroupUuid,
                            draft.fields.map { field -> field.name to if (field.protected) {
                                EntryValue.Encrypted(EncryptedValue.fromString(field.value))
                            } else EntryValue.Plain(field.value) }, draft.uuid)
                    }
                    val current = requireNotNull(findEntryByUuid(staged.content.group, draft.uuid))
                    val edit = buildNativeEntryEditChangeSet(databaseId, draft.uuid, current, draft.fields,
                        KeePassNativeEntryPresentationUpdate(tags = draft.tags))
                    staged = applier.apply(staged, edit).updatedDatabase
                    val finalEntry = requireNotNull(findEntryByUuid(staged.content.group, draft.uuid))
                    val committed = if (original == null) finalEntry.copy(history = emptyList()) else {
                        nativeMutation.editEntry(original, staged.content.meta, staged.binaries) {
                            finalEntry.copy(history = original.history, times = finalEntry.times?.copy(
                                lastModificationTime = original.times?.lastModificationTime,
                                lastAccessTime = original.times?.lastAccessTime,
                                usageCount = original.times?.usageCount ?: 0,
                            ))
                        }
                    }
                    staged = staged.modifyParentGroup { treeEditor.updateEntryInGroup(this, draft.uuid, committed) }
                    staged = KeePassNativeManagement.moveEntries(staged, setOf(draft.uuid), draft.parentGroupUuid)
                    if (original == null) {
                        pending += requireNotNull(buildCreateEntryChangeSet(staged, databaseId,
                            KeePassChangeTarget.PASSWORD, committed, null, draft.parentGroupUuid))
                    } else {
                        pending += edit
                        if (requireUniqueNativeEntry(loaded.nativeSession.value, draft.uuid).parentGroup.groupUuid != draft.parentGroupUuid) {
                            pending += KeePassChangeSet(databaseId = databaseId, target = KeePassChangeTarget.PASSWORD,
                                operation = KeePassChangeOperation.MOVE_ENTRY, entryUuid = draft.uuid.toString(),
                                baseFingerprint = KeePassEntryFingerprint.build(committed),
                                structurePatch = KeePassStructureChangePatch(targetGroupUuid = draft.parentGroupUuid.toString()))
                        }
                    }
                }
                if (removedUuids.isNotEmpty()) {
                    val deleted = applyEntryStructureChanges(loaded.copy(keePassDatabase = staged), removedUuids.toList(),
                        KeePassChangeTarget.PASSWORD, KeePassChangeOperation.MOVE_TO_RECYCLE_BIN) { entry, uuid, _ -> entry.uuid == uuid }
                    check(deleted.changedCount == removedUuids.size) { "KeePass removed credential is missing or ambiguous" }
                    staged = deleted.database
                    pending += deleted.changeSets
                }
                MutationPlan(updatedDatabase = staged, result = Unit, deferredChanges = pending)
            }
            Result.success(Unit)
        } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled
        } catch (error: Exception) { Result.failure(normalizeError(error)) }
    }

    internal suspend fun saveMonicaSecureItem(
        databaseId: Long, entryUuid: UUID, existing: Boolean, item: SecureItem, expectedRevisionToken: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val photos = buildSecureItemPhotoUpdates(item)
            mutateDatabase(databaseId) { loaded ->
                assertNativeRevision(expectedRevisionToken, loaded.nativeSession.value.revisionToken)
                val original = if (existing) requireUniqueNativeEntry(loaded.nativeSession.value, entryUuid).entry else null
                val safeItem = item.copy(id = original?.fields?.get(FIELD_MONICA_ITEM_ID)?.content?.toLongOrNull() ?: 0L,
                    keepassEntryUuid = entryUuid.toString())
                val result = if (original != null) {
                    updateSecureItemInternal(loaded.keePassDatabase, databaseId, safeItem, photos).also {
                        check(it.changed) { "KeePass secure item no longer matches its UUID" }
                    }
                } else {
                    val created = buildSecureItemEntry(safeItem).copy(uuid = entryUuid)
                    val staged = loaded.keePassDatabase.modifyParentGroup {
                        treeEditor.addEntryToGroupPath(this, safeItem.keepassGroupPath, created)
                    }
                    val photoSync = KeePassSecureItemPhotoAttachments.synchronize(staged, entryUuid, item.itemType, photos)
                    KeePassEntryUpdateResult(photoSync.database, true,
                        listOfNotNull(buildCreateEntryChangeSet(staged, databaseId, KeePassChangeTarget.SECURE_ITEM,
                            created, safeItem.keepassGroupPath)) + buildSecureItemPhotoChangeSets(databaseId, entryUuid,
                            buildConflictEntrySignature(created), photoSync.changes))
                }
                MutationPlan(updatedDatabase = result.database, result = Unit,
                    beforeRemoteUpload = { database, revision -> enqueuePendingChangeSetsIfRemote(database, result.changeSets, revision) })
            }
            Result.success(Unit)
        } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled
        } catch (error: Exception) { Result.failure(normalizeError(error)) }
    }

    internal suspend fun saveMonicaPasskey(databaseId: Long, uuid: UUID, passkey: PasskeyEntry, revision: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            mutateDatabase(databaseId) { loaded ->
                assertNativeRevision(revision, loaded.nativeSession.value.revisionToken)
                requireUniqueNativeEntry(loaded.nativeSession.value, uuid)
                val matches = loaded.projectionBundle.value.entries.filter { matchesPasskeyEntry(it.entry, passkey,
                    loaded.projectionBundle.value.resolutionContext) }
                check(matches.singleOrNull()?.entry?.uuid == uuid) { "KeePass passkey identity is missing or ambiguous" }
                val updated = updatePasskeyInternal(loaded.keePassDatabase, databaseId, passkey.copy(id = 0L))
                check(updated.changed) { "KeePass passkey no longer matches its identity" }
                MutationPlan(updatedDatabase = updated.database, result = Unit,
                    beforeRemoteUpload = { database, token -> enqueuePendingChangeSetsIfRemote(database, updated.changeSets, token) })
            }
            Result.success(Unit)
        } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled
        } catch (error: Exception) { Result.failure(normalizeError(error)) }
    }

    internal suspend fun removeMonicaPasskey(
        databaseId: Long, uuid: UUID, row: PasskeyEntry, revision: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            mutateDatabase(databaseId) { loaded ->
                assertNativeRevision(revision, loaded.nativeSession.value.revisionToken)
                requireUniqueNativeEntry(loaded.nativeSession.value, uuid)
                val bundle = loaded.projectionBundle.value
                val match = bundle.entries.single { matchesPasskeyEntry(it.entry, row, bundle.resolutionContext) }
                val entry = match.entry
                check(entry.uuid == uuid)
                val names = entry.fields.keys.filter {
                    KeePassFieldRegistry.roleOf(it) in setOf(
                        takagi.ru.monica.keepass.KeePassFieldRole.MONICA_PASSKEY,
                        takagi.ru.monica.keepass.KeePassFieldRole.KEEPASS_PASSKEY)
                }
                check(names.isNotEmpty() && names.distinctBy(KeePassFieldRegistry::normalize).size == names.size)
                fun canonical(value: String) = PasskeyCredentialIdCodec.normalize(value) ?: value
                val expected = canonical(row.credentialId)
                val ids = listOf(FIELD_MONICA_PASSKEY_CREDENTIAL_ID, KeePassDxPasskeyCodec.FIELD_CREDENTIAL_ID)
                    .mapNotNull { key -> entry.fields[key]?.content?.takeIf(String::isNotBlank) }
                check(ids.all { canonical(it) == expected })
                entry.fields[FIELD_MONICA_PASSKEY_DATA]?.content?.let {
                    val decoded = checkNotNull(KeePassPasskeySyncCodec.decode(it, databaseId, row.keepassGroupPath, null))
                    check(canonical(decoded.credentialId) == expected)
                }
                val standalone = entry.binaries.isEmpty() && entry.fields.all { (name, value) ->
                    name in names || name in setOf("Title", "UserName", "URL", "Notes") ||
                        (name == "Password" && value.content.isEmpty())
                }
                if (standalone) {
                    val removed = applyEntryStructureChanges(loaded, listOf(uuid), KeePassChangeTarget.PASSKEY,
                        KeePassChangeOperation.MOVE_TO_RECYCLE_BIN) { current, target, _ -> current.uuid == target }
                    check(removed.changedCount == 1)
                    MutationPlan(updatedDatabase = removed.database, result = Unit,
                        beforeRemoteUpload = { database, token -> enqueuePendingChangeSetsIfRemote(database, removed.changeSets, token) })
                } else {
                    // Explicit names only. The regular passkey overlay also owns standard login fields.
                    val patch = KeePassEntryFieldPatch.fromEntryFields(EntryFields.of(), { false }, names)
                        .toChangePatch(KeePassManagedFieldScope.EXPLICIT_ONLY, entry)
                    val changes = buildFieldUpdateChangeSets(loaded.keePassDatabase, databaseId, KeePassChangeTarget.PASSKEY,
                        match, null, patch, includeMoveChange = false)
                    check(changes.isNotEmpty())
                    val updated = KeePassChangeSetApplier().applyAll(loaded.keePassDatabase, changes).updatedDatabase
                    MutationPlan(updatedDatabase = updated, result = Unit,
                        beforeRemoteUpload = { database, token -> enqueuePendingChangeSetsIfRemote(database, changes, token) })
                }
            }
            Result.success(Unit)
        } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (error: Exception) { Result.failure(normalizeError(error)) }
    }

    private fun validateNativeFieldNames(fields: List<KeePassFieldChange>) {
        require(fields.isNotEmpty()) { "KeePass entry requires at least one field" }
        val names = fields.map { it.name }
        require(names.none(String::isBlank)) { "KeePass field name cannot be blank" }
        require(names.size == names.distinct().size) { "KeePass field names must be unique" }
    }

    internal suspend fun replaceNativeEntryPresentation(
        databaseId: Long,
        entryUuid: UUID,
        update: KeePassNativeEntryPresentationUpdate,
        expectedRevisionToken: String,
    ): Result<KeePassNativeEntryRecord> = applyNativeEntryChange(
        databaseId = databaseId,
        entryUuid = entryUuid,
        expectedRevisionToken = expectedRevisionToken,
    ) { current ->
        val generatedIcon = update.customIcon?.let { payload ->
            val (uuid, icon) = KeePassCustomIconEditor.newIcon(
                bytes = payload.bytes,
                name = payload.name.orEmpty(),
            )
            KeePassCustomIconPoolItemPatch(
                uuid = uuid.toString(),
                dataBase64 = Base64.encodeToString(icon.data, Base64.NO_WRAP),
                name = icon.name,
                lastModifiedEpochMillis = icon.lastModified?.toEpochMilli(),
            ) to uuid
        }
        val selectedUuid = update.customIconUuid ?: generatedIcon?.second
        KeePassChangeSet(
            databaseId = databaseId,
            target = KeePassChangeTarget.UNKNOWN_ENTRY,
            operation = KeePassChangeOperation.ENTRY_PRESENTATION_PATCH,
            entryUuid = entryUuid.toString(),
            baseFingerprint = KeePassEntryFingerprint.build(current),
            entryPresentationPatch = KeePassEntryPresentationPatch(
                predefinedIconName = update.predefinedIcon?.name,
                customIconUuid = selectedUuid?.toString(),
                clearCustomIcon = update.clearCustomIcon,
                customIcon = generatedIcon?.first,
                removeCustomIconUuid = update.removeCustomIconUuid?.toString(),
                basePresentationSignature = KeePassEntryFingerprint.buildPresentation(current),
                autoType = update.autoType,
                tags = update.tags,
                expires = update.expires,
                expiryTimeEpochMillis = update.expiryTime?.toEpochMilli(),
                basePropertiesSignature = if (update.tags != null || update.expires != null || update.expiryTime != null) {
                    KeePassEntryFingerprint.buildProperties(current)
                } else null,
            ),
        )
    }

    internal suspend fun updateNativeCustomIconPool(
        databaseId: Long,
        update: KeePassNativeCustomIconPoolUpdate,
        expectedRevisionToken: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            mutateDatabase(databaseId) { loaded ->
                assertNativeRevision(expectedRevisionToken, loaded.nativeSession.value.revisionToken)
                val upsert = update.upsert.map { item ->
                    val existing = loaded.keePassDatabase.content.meta.customIcons[item.uuid]
                    val bytes = item.bytes ?: existing?.data
                        ?: throw IllegalArgumentException("Custom icon not found: ${item.uuid}")
                    KeePassCustomIconPoolItemPatch(
                        uuid = item.uuid.toString(),
                        dataBase64 = Base64.encodeToString(bytes, Base64.NO_WRAP),
                        name = item.name ?: existing?.name,
                        lastModifiedEpochMillis = item.lastModified?.toEpochMilli()
                            ?: existing?.lastModified?.toEpochMilli(),
                    )
                }
                val changeSet = KeePassChangeSet(
                    databaseId = databaseId,
                    target = KeePassChangeTarget.UNKNOWN_ENTRY,
                    operation = KeePassChangeOperation.CUSTOM_ICON_POOL_PATCH,
                    entryUuid = null,
                    baseFingerprint = null,
                    customIconPoolPatch = KeePassCustomIconPoolChangePatch(
                        upsert = upsert,
                        removeUuids = update.remove.map(UUID::toString),
                    ),
                )
                MutationPlan(
                    updatedDatabase = KeePassChangeSetApplier().apply(
                        loaded.keePassDatabase,
                        changeSet,
                    ).updatedDatabase,
                    result = Unit,
                    beforeRemoteUpload = { database, workingRevision ->
                        enqueuePendingChangeSetsIfRemote(database, listOf(changeSet), workingRevision)
                    },
                )
            }
            Result.success(Unit)
        } catch (error: Exception) {
            Result.failure(normalizeError(error))
        }
    }

    internal suspend fun restoreNativeEntryHistory(
        databaseId: Long,
        entryUuid: UUID,
        historyIndex: Int,
        expectedRevisionToken: String
    ): Result<KeePassNativeEntryRecord> = applyNativeEntryChange(
        databaseId = databaseId,
        entryUuid = entryUuid,
        expectedRevisionToken = expectedRevisionToken
    ) { current ->
        val snapshot = current.history.getOrNull(historyIndex)
            ?: throw IllegalArgumentException("KeePass history version not found: $historyIndex")
        KeePassChangeSet(
            databaseId = databaseId,
            target = KeePassChangeTarget.UNKNOWN_ENTRY,
            operation = KeePassChangeOperation.RESTORE_HISTORY,
            entryUuid = entryUuid.toString(),
            baseFingerprint = KeePassEntryFingerprint.build(current),
            historyPatch = KeePassHistoryChangePatch(
                historyIndex = historyIndex,
                expectedSnapshotFingerprint = KeePassEntryFingerprint.build(snapshot)
            )
        )
    }

    internal suspend fun deleteNativeEntryHistory(
        databaseId: Long,
        entryUuid: UUID,
        historyIndex: Int,
        expectedRevisionToken: String
    ): Result<KeePassNativeEntryRecord> = applyNativeEntryChange(
        databaseId = databaseId,
        entryUuid = entryUuid,
        expectedRevisionToken = expectedRevisionToken
    ) { current ->
        val snapshot = current.history.getOrNull(historyIndex)
            ?: throw IllegalArgumentException("KeePass history version not found: $historyIndex")
        KeePassChangeSet(
            databaseId = databaseId,
            target = KeePassChangeTarget.UNKNOWN_ENTRY,
            operation = KeePassChangeOperation.DELETE_HISTORY,
            entryUuid = entryUuid.toString(),
            baseFingerprint = KeePassEntryFingerprint.build(current),
            historyPatch = KeePassHistoryChangePatch(
                historyIndex = historyIndex,
                expectedSnapshotFingerprint = KeePassEntryFingerprint.build(snapshot)
            )
        )
    }

    internal suspend fun createNativeGroup(
        databaseId: Long,
        parentGroupUuid: UUID,
        name: String,
        expectedRevisionToken: String,
        properties: KeePassNativeGroupUpdate? = null
    ): Result<KeePassNativeGroupRecord> = withContext(Dispatchers.IO) {
        try {
            val normalizedName = name.trim().takeIf { it.isNotEmpty() }
                ?: throw IllegalArgumentException("KeePass group name cannot be empty")
            val newGroupUuid = UUID.randomUUID()
            mutateDatabase(databaseId) { loaded ->
                assertNativeRevision(expectedRevisionToken, loaded.nativeSession.value.revisionToken)
                val parent = requireUniqueNativeGroup(loaded.nativeSession.value, parentGroupUuid)
                val changeSet = KeePassChangeSet(
                    databaseId = databaseId,
                    target = KeePassChangeTarget.GROUP,
                    operation = KeePassChangeOperation.CREATE_GROUP,
                    entryUuid = null,
                    baseFingerprint = null,
                    baseGroupPath = parent.legacyPath,
                    baseGroupUuid = parentGroupUuid.toString(),
                    structurePatch = KeePassStructureChangePatch(
                        sourceGroupUuid = newGroupUuid.toString(),
                        targetGroupUuid = parentGroupUuid.toString(),
                        groupName = normalizedName
                    )
                )
                val createdDatabase = KeePassChangeSetApplier().apply(
                        loaded.keePassDatabase,
                        changeSet
                    ).updatedDatabase
                val updatedDatabase = properties?.let { update ->
                    KeePassNativeManagement.updateGroup(
                        database = createdDatabase,
                        groupUuid = newGroupUuid,
                        update = update.copy(name = normalizedName),
                    )
                } ?: createdDatabase
                MutationPlan(
                    updatedDatabase = updatedDatabase,
                    result = Unit,
                    beforeRemoteUpload = { database, workingRevision ->
                        enqueuePendingChangeSetsIfRemote(database, listOf(changeSet), workingRevision)
                    }
                )
            }
            Result.success(loadUniqueNativeGroupRecord(databaseId, newGroupUuid))
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    internal suspend fun renameNativeGroup(
        databaseId: Long,
        groupUuid: UUID,
        newName: String,
        expectedRevisionToken: String
    ): Result<KeePassNativeGroupRecord> = withContext(Dispatchers.IO) {
        try {
            val normalizedName = newName.trim().takeIf { it.isNotEmpty() }
                ?: throw IllegalArgumentException("KeePass group name cannot be empty")
            mutateDatabase(databaseId) { loaded ->
                assertNativeRevision(expectedRevisionToken, loaded.nativeSession.value.revisionToken)
                val current = requireUniqueNativeGroup(loaded.nativeSession.value, groupUuid)
                val changeSet = KeePassChangeSet(
                    databaseId = databaseId,
                    target = KeePassChangeTarget.GROUP,
                    operation = KeePassChangeOperation.RENAME_GROUP,
                    entryUuid = null,
                    baseFingerprint = null,
                    baseGroupPath = current.legacyPath,
                    baseGroupUuid = groupUuid.toString(),
                    structurePatch = KeePassStructureChangePatch(
                        sourceGroupPath = current.legacyPath,
                        sourceGroupUuid = groupUuid.toString(),
                        newGroupName = normalizedName
                    )
                )
                MutationPlan(
                    updatedDatabase = KeePassChangeSetApplier().apply(
                        loaded.keePassDatabase,
                        changeSet
                    ).updatedDatabase,
                    result = Unit,
                    beforeRemoteUpload = { database, workingRevision ->
                        enqueuePendingChangeSetsIfRemote(database, listOf(changeSet), workingRevision)
                    }
                )
            }
            Result.success(loadUniqueNativeGroupRecord(databaseId, groupUuid))
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    internal suspend fun moveNativeGroup(
        databaseId: Long,
        groupUuid: UUID,
        targetParentGroupUuid: UUID,
        expectedRevisionToken: String
    ): Result<KeePassNativeGroupRecord> = withContext(Dispatchers.IO) {
        try {
            mutateDatabase(databaseId) { loaded ->
                assertNativeRevision(expectedRevisionToken, loaded.nativeSession.value.revisionToken)
                val current = requireUniqueNativeGroup(loaded.nativeSession.value, groupUuid)
                val target = requireUniqueNativeGroup(loaded.nativeSession.value, targetParentGroupUuid)
                if (current.parentGroup == target.identity) {
                    return@mutateDatabase MutationPlan(loaded.keePassDatabase, Unit)
                }
                val changeSet = KeePassChangeSet(
                    databaseId = databaseId,
                    target = KeePassChangeTarget.GROUP,
                    operation = KeePassChangeOperation.MOVE_GROUP,
                    entryUuid = null,
                    baseFingerprint = null,
                    baseGroupPath = current.legacyPath,
                    baseGroupUuid = current.parentGroup?.groupUuid?.toString(),
                    structurePatch = KeePassStructureChangePatch(
                        sourceGroupPath = current.legacyPath,
                        sourceGroupUuid = groupUuid.toString(),
                        targetGroupPath = target.legacyPath,
                        targetGroupUuid = targetParentGroupUuid.toString(),
                        groupName = current.group.name
                    )
                )
                MutationPlan(
                    updatedDatabase = KeePassChangeSetApplier().apply(
                        loaded.keePassDatabase,
                        changeSet
                    ).updatedDatabase,
                    result = Unit,
                    beforeRemoteUpload = { database, workingRevision ->
                        enqueuePendingChangeSetsIfRemote(database, listOf(changeSet), workingRevision)
                    }
                )
            }
            Result.success(loadUniqueNativeGroupRecord(databaseId, groupUuid))
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    internal suspend fun moveNativeGroups(
        databaseId: Long,
        groupUuids: Set<UUID>,
        targetParentGroupUuid: UUID,
        expectedRevisionToken: String,
    ): Result<List<KeePassNativeGroupRecord>> = withContext(Dispatchers.IO) {
        try {
            require(groupUuids.isNotEmpty()) { strings.get(R.string.keepass_error_select_folder) }
            var movedUuids = emptySet<UUID>()
            mutateDatabase(databaseId) { loaded ->
                assertNativeRevision(expectedRevisionToken, loaded.nativeSession.value.revisionToken)
                groupUuids.forEach { uuid -> requireUniqueNativeGroup(loaded.nativeSession.value, uuid) }
                val target = requireUniqueNativeGroup(loaded.nativeSession.value, targetParentGroupUuid)
                movedUuids = groupUuids
                val changeSets = groupUuids.sortedBy(UUID::toString).map { uuid ->
                    val current = requireUniqueNativeGroup(loaded.nativeSession.value, uuid)
                    KeePassChangeSet(
                        databaseId = databaseId,
                        target = KeePassChangeTarget.GROUP,
                        operation = KeePassChangeOperation.MOVE_GROUP,
                        entryUuid = null,
                        baseFingerprint = null,
                        baseGroupPath = current.legacyPath,
                        baseGroupUuid = current.parentGroup?.groupUuid?.toString(),
                        structurePatch = KeePassStructureChangePatch(
                            sourceGroupPath = current.legacyPath,
                            sourceGroupUuid = uuid.toString(),
                            targetGroupPath = target.legacyPath,
                            targetGroupUuid = targetParentGroupUuid.toString(),
                            groupName = current.group.name,
                        ),
                    )
                }
                val updated = KeePassNativeManagement.moveGroups(
                    database = loaded.keePassDatabase,
                    groupUuids = groupUuids,
                    targetParentGroupUuid = targetParentGroupUuid,
                    strings = strings,
                )
                MutationPlan(
                    updatedDatabase = updated,
                    result = Unit,
                    beforeRemoteUpload = { database, workingRevision ->
                        enqueuePendingChangeSetsIfRemote(database, changeSets, workingRevision)
                    },
                )
            }
            Result.success(movedUuids.map { loadUniqueNativeGroupRecord(databaseId, it) })
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    internal suspend fun deleteNativeGroup(
        databaseId: Long,
        groupUuid: UUID,
        expectedRevisionToken: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            mutateDatabase(databaseId) { loaded ->
                assertNativeRevision(expectedRevisionToken, loaded.nativeSession.value.revisionToken)
                val current = requireUniqueNativeGroup(loaded.nativeSession.value, groupUuid)
                val changeSet = KeePassChangeSet(
                    databaseId = databaseId,
                    target = KeePassChangeTarget.GROUP,
                    operation = KeePassChangeOperation.DELETE_GROUP,
                    entryUuid = null,
                    baseFingerprint = null,
                    baseGroupPath = current.legacyPath,
                    baseGroupUuid = current.parentGroup?.groupUuid?.toString(),
                    structurePatch = KeePassStructureChangePatch(
                        sourceGroupPath = current.legacyPath,
                        sourceGroupUuid = groupUuid.toString(),
                        groupName = current.group.name
                    )
                )
                MutationPlan(
                    updatedDatabase = KeePassChangeSetApplier().apply(
                        loaded.keePassDatabase,
                        changeSet
                    ).updatedDatabase,
                    result = Unit,
                    beforeRemoteUpload = { database, workingRevision ->
                        enqueuePendingChangeSetsIfRemote(database, listOf(changeSet), workingRevision)
                    }
                )
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    internal suspend fun createNativeEntry(
        databaseId: Long,
        parentGroupUuid: UUID,
        fields: List<KeePassFieldChange>,
        expectedRevisionToken: String
    ): Result<KeePassNativeEntryRecord> = withContext(Dispatchers.IO) {
        try {
            require(fields.isNotEmpty()) { "KeePass entry requires at least one field" }
            val normalizedNames = fields.map { it.name }
            require(normalizedNames.none { it.isBlank() }) { "KeePass field name cannot be blank" }
            require(normalizedNames.size == normalizedNames.distinct().size) {
                "KeePass field names must be unique"
            }
            val entryUuid = UUID.randomUUID()
            mutateDatabase(databaseId) { loaded ->
                assertNativeRevision(expectedRevisionToken, loaded.nativeSession.value.revisionToken)
                requireUniqueNativeGroup(loaded.nativeSession.value, parentGroupUuid)
                MutationPlan(
                    updatedDatabase = KeePassNativeManagement.createEntry(
                        database = loaded.keePassDatabase,
                        targetGroupUuid = parentGroupUuid,
                        fields = fields.map { field ->
                            field.name to if (field.protected) {
                                EntryValue.Encrypted(EncryptedValue.fromString(field.value))
                            } else {
                                EntryValue.Plain(field.value)
                            }
                        },
                        entryUuid = entryUuid
                    ),
                    result = Unit
                )
            }
            Result.success(loadUniqueNativeEntryRecord(databaseId, entryUuid))
        } catch (error: Exception) {
            Result.failure(normalizeError(error))
        }
    }

    internal suspend fun createNativeEntryWithAttachmentsFromUris(
        databaseId: Long,
        parentGroupUuid: UUID,
        fields: List<KeePassFieldChange>,
        sourceUris: List<Uri>,
        expectedRevisionToken: String
    ): Result<KeePassNativeEntryRecord> = withContext(Dispatchers.IO) {
        try {
            require(fields.isNotEmpty()) { "KeePass entry requires at least one field" }
            val normalizedNames = fields.map { it.name }
            require(normalizedNames.none { it.isBlank() }) { "KeePass field name cannot be blank" }
            require(normalizedNames.size == normalizedNames.distinct().size) {
                "KeePass field names must be unique"
            }
            val attachments = readNativeAttachmentPayloads(sourceUris)
            val entryUuid = UUID.randomUUID()
            mutateDatabase(databaseId) { loaded ->
                assertNativeRevision(expectedRevisionToken, loaded.nativeSession.value.revisionToken)
                requireUniqueNativeGroup(loaded.nativeSession.value, parentGroupUuid)
                requirePreflightAllowed(
                    KeePassWritePreflight.evaluateRuntime(
                        currentDatabaseBytes = loaded.sourceRevision.sizeBytes,
                        incomingPayloadBytes = attachments.sumOf { payload -> payload.bytes.size.toLong() }
                    )
                )
                val created = KeePassNativeManagement.createEntry(
                    database = loaded.keePassDatabase,
                    targetGroupUuid = parentGroupUuid,
                    fields = fields.map { field ->
                        field.name to if (field.protected) {
                            EntryValue.Encrypted(EncryptedValue.fromString(field.value))
                        } else {
                            EntryValue.Plain(field.value)
                        }
                    },
                    entryUuid = entryUuid
                )
                val withAttachments = attachments.fold(created) { database, payload ->
                    KeePassNativeManagement.addAttachment(
                        database = database,
                        entryUuid = entryUuid,
                        fileName = payload.fileName,
                        bytes = payload.bytes
                    )
                }
                MutationPlan(updatedDatabase = withAttachments, result = Unit)
            }
            Result.success(loadUniqueNativeEntryRecord(databaseId, entryUuid))
        } catch (error: OutOfMemoryError) {
            Result.failure(error)
        } catch (error: Exception) {
            Result.failure(normalizeError(error))
        }
    }

    internal suspend fun duplicateNativeEntry(
        databaseId: Long,
        entryUuid: UUID,
        targetGroupUuid: UUID,
        expectedRevisionToken: String
    ): Result<KeePassNativeEntryRecord> = withContext(Dispatchers.IO) {
        try {
            val copiedUuid = UUID.randomUUID()
            mutateDatabase(databaseId) { loaded ->
                assertNativeRevision(expectedRevisionToken, loaded.nativeSession.value.revisionToken, entryUuid)
                requireUniqueNativeEntry(loaded.nativeSession.value, entryUuid)
                requireUniqueNativeGroup(loaded.nativeSession.value, targetGroupUuid)
                MutationPlan(
                    updatedDatabase = KeePassNativeManagement.duplicateEntry(
                        database = loaded.keePassDatabase,
                        sourceEntryUuid = entryUuid,
                        targetGroupUuid = targetGroupUuid,
                        newEntryUuid = copiedUuid
                    ),
                    result = Unit
                )
            }
            Result.success(loadUniqueNativeEntryRecord(databaseId, copiedUuid))
        } catch (error: Exception) {
            Result.failure(normalizeError(error))
        }
    }

    /** Saves a complete native entry as a KeePass entry template. */
    internal suspend fun saveNativeEntryAsTemplate(
        databaseId: Long,
        entryUuid: UUID,
        titleOverride: String? = null,
        expectedRevisionToken: String,
    ): Result<KeePassNativeEntryRecord> = withContext(Dispatchers.IO) {
        try {
            var templateUuid: UUID? = null
            mutateDatabase(databaseId) { loaded ->
                assertNativeRevision(expectedRevisionToken, loaded.nativeSession.value.revisionToken, entryUuid)
                requireUniqueNativeEntry(loaded.nativeSession.value, entryUuid)
                val mutation = KeePassTemplateEngine.saveAsTemplate(
                    database = loaded.keePassDatabase,
                    sourceEntryUuid = entryUuid,
                    titleOverride = titleOverride,
                )
                templateUuid = mutation.entryUuid
                MutationPlan(
                    updatedDatabase = mutation.database,
                    result = Unit,
                )
            }
            Result.success(loadUniqueNativeEntryRecord(databaseId, requireNotNull(templateUuid)))
        } catch (error: Exception) {
            Result.failure(normalizeError(error))
        }
    }

    /** Creates a normal entry from a template while preserving all native metadata. */
    internal suspend fun instantiateNativeTemplate(
        databaseId: Long,
        templateEntryUuid: UUID,
        targetGroupUuid: UUID,
        titleOverride: String? = null,
        expectedRevisionToken: String,
    ): Result<KeePassNativeEntryRecord> = withContext(Dispatchers.IO) {
        try {
            var createdUuid: UUID? = null
            mutateDatabase(databaseId) { loaded ->
                assertNativeRevision(expectedRevisionToken, loaded.nativeSession.value.revisionToken, templateEntryUuid)
                requireUniqueNativeEntry(loaded.nativeSession.value, templateEntryUuid)
                requireUniqueNativeGroup(loaded.nativeSession.value, targetGroupUuid)
                val mutation = KeePassTemplateEngine.instantiate(
                    database = loaded.keePassDatabase,
                    templateEntryUuid = templateEntryUuid,
                    targetGroupUuid = targetGroupUuid,
                    titleOverride = titleOverride,
                )
                createdUuid = mutation.entryUuid
                MutationPlan(
                    updatedDatabase = mutation.database,
                    result = Unit,
                )
            }
            Result.success(loadUniqueNativeEntryRecord(databaseId, requireNotNull(createdUuid)))
        } catch (error: Exception) {
            Result.failure(normalizeError(error))
        }
    }

    internal suspend fun deleteNativeTemplate(
        databaseId: Long,
        templateEntryUuid: UUID,
        expectedRevisionToken: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            mutateDatabase(databaseId) { loaded ->
                assertNativeRevision(expectedRevisionToken, loaded.nativeSession.value.revisionToken, templateEntryUuid)
                requireUniqueNativeEntry(loaded.nativeSession.value, templateEntryUuid)
                MutationPlan(
                    updatedDatabase = KeePassTemplateEngine.deleteTemplate(
                        loaded.keePassDatabase,
                        templateEntryUuid,
                    ),
                    result = Unit,
                )
            }
            Result.success(Unit)
        } catch (error: Exception) {
            Result.failure(normalizeError(error))
        }
    }

    internal suspend fun moveNativeEntries(
        databaseId: Long,
        entryUuids: Set<UUID>,
        targetGroupUuid: UUID,
        expectedRevisionToken: String
    ): Result<List<KeePassNativeEntryRecord>> = withContext(Dispatchers.IO) {
        try {
            mutateDatabase(databaseId) { loaded ->
                assertNativeRevision(expectedRevisionToken, loaded.nativeSession.value.revisionToken)
                entryUuids.forEach { uuid -> requireUniqueNativeEntry(loaded.nativeSession.value, uuid) }
                requireUniqueNativeGroup(loaded.nativeSession.value, targetGroupUuid)
                MutationPlan(
                    updatedDatabase = KeePassNativeManagement.moveEntries(
                        loaded.keePassDatabase,
                        entryUuids,
                        targetGroupUuid
                    ),
                    result = Unit
                )
            }
            Result.success(entryUuids.map { uuid -> loadUniqueNativeEntryRecord(databaseId, uuid) })
        } catch (error: Exception) {
            Result.failure(logMutationFailure("moveNativeEntries", databaseId, error))
        }
    }

    /** One revision-checked mutation for mixed selected groups and entries. */
    internal suspend fun deleteNativeManagerSelection(databaseId: Long, entries: Set<UUID>, groups: Set<UUID>,
        expectedRevision: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            mutateDatabase(databaseId) { loaded ->
                check(takagi.ru.monica.security.SessionManager.isUnlocked.value) { "The vault is locked." }
                assertNativeRevision(expectedRevision, loaded.nativeSession.value.revisionToken)
                require(entries.isNotEmpty() || groups.isNotEmpty())
                val changes = groups.map { uuid ->
                    val record = requireUniqueNativeGroup(loaded.nativeSession.value, uuid)
                    KeePassChangeSet(databaseId = databaseId, target = KeePassChangeTarget.GROUP,
                        operation = KeePassChangeOperation.DELETE_GROUP, entryUuid = null, baseFingerprint = null,
                        baseGroupPath = record.legacyPath, baseGroupUuid = record.parentGroup?.groupUuid?.toString(),
                        structurePatch = KeePassStructureChangePatch(sourceGroupPath = record.legacyPath,
                            sourceGroupUuid = uuid.toString(), groupName = record.group.name))
                } + entries.map { uuid ->
                    val record = requireUniqueNativeEntry(loaded.nativeSession.value, uuid)
                    KeePassChangeSet(databaseId = databaseId, target = KeePassChangeTarget.UNKNOWN_ENTRY,
                        operation = KeePassChangeOperation.PERMANENT_DELETE, entryUuid = uuid.toString(),
                        baseFingerprint = buildConflictEntrySignature(record.entry),
                        baseGroupPath = record.legacyGroupPath, baseGroupUuid = record.parentGroup.groupUuid.toString(),
                        structurePatch = KeePassStructureChangePatch(sourceGroupPath = record.legacyGroupPath,
                            sourceGroupUuid = record.parentGroup.groupUuid.toString()))
                }
                val applier = KeePassChangeSetApplier()
                val updated = changes.fold(loaded.keePassDatabase) { db, change -> applier.apply(db, change).updatedDatabase }
                MutationPlan(updatedDatabase = updated, result = Unit,
                    beforeRemoteUpload = { database, workingRevision -> enqueuePendingChangeSetsIfRemote(database, changes, workingRevision) },
                    afterWrite = { database, written -> dao.updateEntryCount(database.id, countEntries(written.content.group)) })
            }
            Unit
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
    }

    internal suspend fun deleteNativeEntries(
        databaseId: Long,
        entryUuids: Set<UUID>,
        mode: KeePassNativeDeleteMode,
        expectedRevisionToken: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            mutateDatabase(databaseId) { loaded ->
                assertNativeRevision(expectedRevisionToken, loaded.nativeSession.value.revisionToken)
                entryUuids.forEach { uuid -> requireUniqueNativeEntry(loaded.nativeSession.value, uuid) }
                val deleted = applyEntryStructureChanges(loaded, entryUuids.toList(), KeePassChangeTarget.UNKNOWN_ENTRY,
                    if (mode == KeePassNativeDeleteMode.RECYCLE_BIN) KeePassChangeOperation.MOVE_TO_RECYCLE_BIN else KeePassChangeOperation.PERMANENT_DELETE
                ) { entry, uuid, _ -> entry.uuid == uuid }
                check(deleted.changedCount == entryUuids.size) { "KeePass delete selection is stale" }
                MutationPlan(
                    updatedDatabase = deleted.database,
                    result = Unit,
                    beforeRemoteUpload = { database, token -> enqueuePendingChangeSetsIfRemote(database, deleted.changeSets, token) }
                )
            }
            Result.success(Unit)
        } catch (error: Exception) {
            Result.failure(normalizeError(error))
        }
    }

    internal suspend fun renameNativeAttachment(
        databaseId: Long,
        entryUuid: UUID,
        attachmentHashHex: String,
        newName: String,
        expectedRevisionToken: String
    ): Result<KeePassNativeEntryRecord> = renameNativeAttachment(
        databaseId = databaseId,
        entryUuid = entryUuid,
        attachmentHashHex = attachmentHashHex,
        currentName = null,
        newName = newName,
        expectedRevisionToken = expectedRevisionToken
    )

    internal suspend fun renameNativeAttachment(
        databaseId: Long,
        entryUuid: UUID,
        attachmentHashHex: String,
        currentName: String?,
        newName: String,
        expectedRevisionToken: String
    ): Result<KeePassNativeEntryRecord> = withContext(Dispatchers.IO) {
        try {
            mutateDatabase(databaseId) { loaded ->
                assertNativeRevision(expectedRevisionToken, loaded.nativeSession.value.revisionToken, entryUuid)
                requireUniqueNativeEntry(loaded.nativeSession.value, entryUuid)
                MutationPlan(
                    updatedDatabase = KeePassNativeManagement.renameAttachment(
                        loaded.keePassDatabase,
                        entryUuid,
                        attachmentHashHex.toByteStringHash(),
                        currentName,
                        newName
                    ),
                    result = Unit
                )
            }
            Result.success(loadUniqueNativeEntryRecord(databaseId, entryUuid))
        } catch (error: Exception) {
            Result.failure(normalizeError(error))
        }
    }

    internal suspend fun addNativeAttachment(
        databaseId: Long,
        entryUuid: UUID,
        fileName: String,
        bytes: ByteArray,
        expectedRevisionToken: String
    ): Result<KeePassNativeEntryRecord> = withContext(Dispatchers.IO) {
        try {
            mutateDatabase(databaseId) { loaded ->
                assertNativeRevision(expectedRevisionToken, loaded.nativeSession.value.revisionToken, entryUuid)
                requireUniqueNativeEntry(loaded.nativeSession.value, entryUuid)
                requirePreflightAllowed(
                    KeePassWritePreflight.evaluateRuntime(
                        currentDatabaseBytes = loaded.sourceRevision.sizeBytes,
                        incomingPayloadBytes = bytes.size.toLong()
                    )
                )
                MutationPlan(
                    updatedDatabase = KeePassNativeManagement.addAttachment(
                        database = loaded.keePassDatabase,
                        entryUuid = entryUuid,
                        fileName = fileName,
                        bytes = bytes
                    ),
                    result = Unit
                )
            }
            Result.success(loadUniqueNativeEntryRecord(databaseId, entryUuid))
        } catch (error: OutOfMemoryError) {
            Result.failure(error)
        } catch (error: Exception) {
            Result.failure(normalizeError(error))
        }
    }

    internal suspend fun addNativeAttachmentFromUri(
        databaseId: Long,
        entryUuid: UUID,
        sourceUri: Uri,
        expectedRevisionToken: String
    ): Result<KeePassNativeEntryRecord> = withContext(Dispatchers.IO) {
        try {
            val metadata = AttachmentUriMetadata.resolve(context, sourceUri)
            val loaded = loadDatabase(databaseId)
            assertNativeRevision(expectedRevisionToken, loaded.nativeSession.value.revisionToken, entryUuid)
            requireUniqueNativeEntry(loaded.nativeSession.value, entryUuid)
            val descriptorSize = runCatching {
                context.contentResolver.openAssetFileDescriptor(sourceUri, "r")?.use { descriptor ->
                    descriptor.length.takeIf { it >= 0L }
                }
            }.getOrNull()
            val declaredSize = metadata.sizeBytes.takeIf { it >= 0L } ?: descriptorSize
            if (declaredSize != null) {
                requirePreflightAllowed(
                    KeePassWritePreflight.evaluateRuntime(
                        currentDatabaseBytes = loaded.sourceRevision.sizeBytes,
                        incomingPayloadBytes = declaredSize
                    )
                )
            }
            val bytes = context.contentResolver.openInputStream(sourceUri)?.use { input -> input.readBytes() }
                ?: throw IOException("Unable to read selected attachment")
            Result.success(
                addNativeAttachment(
                    databaseId = databaseId,
                    entryUuid = entryUuid,
                    fileName = metadata.fileName,
                    bytes = bytes,
                    expectedRevisionToken = expectedRevisionToken
                ).getOrThrow()
            )
        } catch (error: OutOfMemoryError) {
            Result.failure(error)
        } catch (error: Exception) {
            Result.failure(normalizeError(error))
        }
    }

    internal suspend fun addNativeAttachmentsFromUris(
        databaseId: Long,
        entryUuid: UUID,
        sourceUris: List<Uri>,
        expectedRevisionToken: String
    ): Result<KeePassNativeEntryRecord> = withContext(Dispatchers.IO) {
        try {
            if (sourceUris.isEmpty()) {
                return@withContext Result.success(loadUniqueNativeEntryRecord(databaseId, entryUuid))
            }
            val attachments = readNativeAttachmentPayloads(sourceUris)
            mutateDatabase(databaseId) { loaded ->
                assertNativeRevision(expectedRevisionToken, loaded.nativeSession.value.revisionToken, entryUuid)
                requireUniqueNativeEntry(loaded.nativeSession.value, entryUuid)
                requirePreflightAllowed(
                    KeePassWritePreflight.evaluateRuntime(
                        currentDatabaseBytes = loaded.sourceRevision.sizeBytes,
                        incomingPayloadBytes = attachments.sumOf { payload -> payload.bytes.size.toLong() }
                    )
                )
                val updated = attachments.fold(loaded.keePassDatabase) { database, payload ->
                    KeePassNativeManagement.addAttachment(
                        database = database,
                        entryUuid = entryUuid,
                        fileName = payload.fileName,
                        bytes = payload.bytes
                    )
                }
                MutationPlan(updatedDatabase = updated, result = Unit)
            }
            Result.success(loadUniqueNativeEntryRecord(databaseId, entryUuid))
        } catch (error: OutOfMemoryError) {
            Result.failure(error)
        } catch (error: Exception) {
            Result.failure(normalizeError(error))
        }
    }

    private data class NativeAttachmentPayload(
        val fileName: String,
        val bytes: ByteArray
    )

    private fun readNativeAttachmentPayloads(sourceUris: List<Uri>): List<NativeAttachmentPayload> {
        return sourceUris.distinctBy(Uri::toString).map { sourceUri ->
            val metadata = AttachmentUriMetadata.resolve(context, sourceUri)
            val bytes = context.contentResolver.openInputStream(sourceUri)?.use { input -> input.readBytes() }
                ?: throw IOException("Unable to read selected attachment: ${metadata.fileName}")
            NativeAttachmentPayload(metadata.fileName, bytes)
        }
    }

    internal suspend fun deleteNativeAttachment(
        databaseId: Long,
        entryUuid: UUID,
        attachmentHashHex: String,
        currentName: String?,
        expectedRevisionToken: String
    ): Result<KeePassNativeEntryRecord> = withContext(Dispatchers.IO) {
        try {
            mutateDatabase(databaseId) { loaded ->
                assertNativeRevision(expectedRevisionToken, loaded.nativeSession.value.revisionToken, entryUuid)
                requireUniqueNativeEntry(loaded.nativeSession.value, entryUuid)
                MutationPlan(
                    updatedDatabase = KeePassNativeManagement.deleteAttachment(
                        database = loaded.keePassDatabase,
                        entryUuid = entryUuid,
                        hash = attachmentHashHex.toByteStringHash(),
                        currentName = currentName
                    ),
                    result = Unit
                )
            }
            Result.success(loadUniqueNativeEntryRecord(databaseId, entryUuid))
        } catch (error: Exception) {
            Result.failure(normalizeError(error))
        }
    }

    /** Copy the complete native group profile, retaining metadata absent from the editor. */
    internal suspend fun copyManagerGroupProfile(databaseId: Long, targetUuid: UUID,
        source: KeePassNativeGroupRecord): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            mutateDatabase(databaseId) { loaded ->
                requireUniqueNativeGroup(loaded.nativeSession.value, targetUuid)
                val iconUuid = source.customIcon?.let { UUID.randomUUID() }
                fun replace(group: Group): Group = if (group.uuid == targetUuid) {
                    source.nativeGroup.copy(uuid = targetUuid, groups = group.groups, entries = group.entries,
                        customIconUuid = iconUuid ?: source.customIconUuid)
                } else group.copy(groups = group.groups.map(::replace))
                var updated = loaded.keePassDatabase.modifyParentGroup { replace(this) }
                if (iconUuid != null) updated = updated.modifyCustomIcons { it + (iconUuid to requireNotNull(source.customIcon)) }
                MutationPlan(updatedDatabase = updated, result = Unit)
            }
        }
    }

    internal suspend fun updateNativeGroupProperties(
        databaseId: Long,
        groupUuid: UUID,
        update: KeePassNativeGroupUpdate,
        expectedRevisionToken: String
    ): Result<KeePassNativeGroupRecord> = withContext(Dispatchers.IO) {
        try {
            mutateDatabase(databaseId) { loaded ->
                assertNativeRevision(expectedRevisionToken, loaded.nativeSession.value.revisionToken)
                requireUniqueNativeGroup(loaded.nativeSession.value, groupUuid)
                MutationPlan(
                    updatedDatabase = KeePassNativeManagement.updateGroup(
                    loaded.keePassDatabase,
                    groupUuid,
                    update
                ),
                    result = Unit
                )
            }
            Result.success(loadUniqueNativeGroupRecord(databaseId, groupUuid))
        } catch (error: Exception) {
            Result.failure(normalizeError(error))
        }
    }

    internal suspend fun inspectNativeDatabaseIntegrity(
        databaseId: Long
    ): Result<KeePassIntegrityReport> = withContext(Dispatchers.IO) {
        runCatching { KeePassDatabaseMaintenance.inspect(loadDatabase(databaseId).keePassDatabase) }
            .fold(
                onSuccess = Result.Companion::success,
                onFailure = { error -> Result.failure(normalizeError(error)) }
            )
    }

    internal suspend fun repairNativeDatabase(
        databaseId: Long,
        options: KeePassMaintenanceOptions = KeePassMaintenanceOptions()
    ): Result<KeePassMaintenanceExecution> = withContext(Dispatchers.IO) {
        try {
            accessPolicy.requireWritable(databaseId)
            val registration = dao.getDatabaseById(databaseId)
                ?: throw IllegalArgumentException("KeePass database not found: $databaseId")
            val recovery = openDatabaseStreamSource(registration).use { source ->
                recoveryStore.create(databaseId, source.openStream())
            }
            val repair = mutateDatabase(databaseId) { loaded ->
                val result = KeePassDatabaseMaintenance.repair(loaded.keePassDatabase, options)
                MutationPlan(updatedDatabase = result.database, result = result)
            }
            Result.success(
                KeePassMaintenanceExecution(
                    result = repair,
                    recoveryRecord = recoveryStore.list(databaseId)
                        .firstOrNull { record -> record.file == recovery.file }
                        ?: KeePassRecoveryRecord(
                            databaseId = databaseId,
                            file = recovery.file,
                            createdAt = recovery.createdAt,
                            revision = recovery.revision,
                            verified = recoveryStore.verify(recovery),
                            expectedHashPrefix = recovery.revision.sha256.take(12)
                        )
                )
            )
        } catch (error: Exception) {
            Result.failure(normalizeError(error))
        }
    }

    internal fun listRecoveryCopies(databaseId: Long): List<KeePassRecoveryRecord> =
        recoveryStore.list(databaseId)

    internal suspend fun exportRecoveryCopy(
        record: KeePassRecoveryRecord,
        destinationUri: Uri
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val revision = KeePassSourceSafety.revisionOf(record.file)
            require(record.verified && revision.sha256.startsWith(record.expectedHashPrefix)) {
                "KeePass recovery copy verification failed"
            }
            record.file.inputStream().use { input ->
                writeUriCopyVerified(destinationUri, input, revision)
            }
        }.fold(
            onSuccess = { Result.success(Unit) },
            onFailure = { error -> Result.failure(normalizeError(error)) }
        )
    }

    internal suspend fun deleteRecoveryCopy(record: KeePassRecoveryRecord): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!recoveryStore.delete(record)) throw IOException("Unable to delete KeePass recovery copy")
            }.fold(
                onSuccess = { Result.success(Unit) },
                onFailure = { error -> Result.failure(normalizeError(error)) }
            )
        }

    internal suspend fun restoreRecoveryCopy(
        databaseId: Long,
        record: KeePassRecoveryRecord
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            accessPolicy.requireWritable(databaseId)
            val loaded = loadDatabase(databaseId)
            require(record.databaseId == databaseId) { "Recovery copy belongs to another database" }
            val recoveryRevision = KeePassSourceSafety.revisionOf(record.file)
            require(record.verified && recoveryRevision.sha256.startsWith(record.expectedHashPrefix)) {
                "KeePass recovery copy verification failed"
            }
            val restoredDatabase = decodeDatabase(
                input = record.file.inputStream(),
                credentials = loaded.credentials,
                header = readFileHeader(record.file),
                sourceName = "recovery:${record.file.name}",
            )
            withDatabaseMutationLocks(listOf(databaseId)) {
                writeRawDatabaseFile(
                    database = loaded.database,
                    credentials = loaded.credentials,
                    keePassDatabase = restoredDatabase,
                    file = record.file,
                    sourceRevision = recoveryRevision,
                    expectedSourceRevision = loaded.sourceRevision,
                )
            }
            Result.success(Unit)
        } catch (error: Exception) {
            Result.failure(normalizeError(error))
        }
    }

    /** Hash the encrypted source; unchanged files require no KDF or projection work. */
    internal suspend fun currentNativeSourceRevision(databaseId: Long): KeePassSourceRevision = withContext(Dispatchers.IO) {
        mutationMutexForDatabase(databaseId).withLock {
            check(isDatabaseUnlocked(databaseId)) { "KeePass database is locked" }
            val registration = requireNotNull(dao.getDatabaseById(databaseId))
            openDatabaseStreamSource(registration).use { it.revision }
        }
    }

    internal suspend fun reloadNativeDatabase(databaseId: Long) = withContext(Dispatchers.IO) {
        withDatabaseMutationLocks(listOf(databaseId)) {
            val previous = synchronized(loadedDatabaseCache) { loadedDatabaseCache[databaseId] }
                ?: error("KeePass database is locked")
            val lockVersion = nativeLockVersions.value[databaseId] ?: 0L
            val recordCountScope = nativeRecordCountCache.capture(databaseId)
            val registration = requireNotNull(dao.getDatabaseById(databaseId))
            openDatabaseStreamSource(registration).use { source ->
                val (decoded, credentials) = decodeDatabaseWithFallback(
                    source, buildCredentials(registration), "reload", registration.resolvedActiveFilePath())
                // A failed decode keeps the last valid session. A concurrent lock/removal must
                // never be undone by a late reload; compare the actual cached instance as well.
                synchronized(loadedDatabaseCache) {
                    check(loadedDatabaseCache[databaseId] === previous &&
                        takagi.ru.monica.security.SessionManager.isUnlocked.value &&
                        (nativeLockVersions.value[databaseId] ?: 0L) == lockVersion) { "KeePass session changed during reload" }
                    val nativeSession = nativeSessionCache.deferred(databaseId, source.revision, decoded)
                    cacheLoadedDatabase(previous.loaded.copy(
                        database = registration, credentials = credentials, keePassDatabase = decoded,
                        nativeSession = nativeSession,
                        nativeBrowser = lazy(LazyThreadSafetyMode.SYNCHRONIZED) { KeePassNativeBrowserBuilder.build(nativeSession.value) },
                        projectionBundle = nativeProjectionBundleCache.deferred(nativeSession),
                        sourceEtag = source.etag, sourceLastModified = source.lastModified,
                        sourceSignature = currentSourceSignature(registration), sourceRevision = source.revision), recordCountScope)
                }
            }
        }
    }

    internal suspend fun saveNativeDatabase(databaseId: Long, expectedRevision: String): Unit = withContext(Dispatchers.IO) {
        mutateDatabase(databaseId) { loaded ->
            assertNativeRevision(expectedRevision, loaded.nativeSession.value.revisionToken)
            MutationPlan(updatedDatabase = loaded.keePassDatabase, result = Unit)
        }
    }

    /** Like KeePassDX's merge-current command: reread this source with the open session's key. */
    internal suspend fun synchronizeCurrentNativeDatabase(databaseId: Long, expectedRevision: String): Int =
        withContext(Dispatchers.IO) {
            withDatabaseMutationLocks(listOf(databaseId)) {
                // Do not call loadDatabase here: its expiry/signature check can discard the
                // very in-memory version that must be merged with another client's write.
                val previous = synchronized(loadedDatabaseCache) { loadedDatabaseCache[databaseId] }
                    ?: error("KeePass database is locked")
                val loaded = previous.loaded
                val registration = requireNotNull(dao.getDatabaseById(databaseId))
                val lockVersion = nativeLockVersions.value[databaseId] ?: 0L
                val recordCountScope = nativeRecordCountCache.capture(databaseId)
                assertNativeRevision(expectedRevision, loaded.sourceRevision.sha256)
                suspend fun requireCurrentSession() {
                    accessPolicy.requireWritable(databaseId)
                    check(sameNativeSourceConfiguration(registration, requireNotNull(dao.getDatabaseById(databaseId))) &&
                        sameNativeSourceConfiguration(registration, loaded.database)) { "KeePass source configuration changed" }
                    synchronized(loadedDatabaseCache) {
                        check(loadedDatabaseCache[databaseId] === previous &&
                            takagi.ru.monica.security.SessionManager.isUnlocked.value &&
                            (nativeLockVersions.value[databaseId] ?: 0L) == lockVersion) { "KeePass session changed during merge" }
                    }
                }
                requireCurrentSession()
                val remoteDb = PasswordDatabase.getDatabase(context)
                val remoteSource = if (registration.isRemoteSource()) {
                    requireNotNull(remoteDb.keepassRemoteSourceDao().getSourceById(requireNotNull(registration.sourceId)))
                } else null
                val fileSource = remoteSource?.let { createRemoteFileSource(registration, it) }
                val stat = fileSource?.stat()
                val remoteVersion = stat?.let {
                    requireNotNull(it.etag ?: it.versionToken) { "Remote version information is unavailable" }
                }
                openDatabaseStreamSource(registration).use { localSource ->
                    if (fileSource != null && localSource.revision != loaded.sourceRevision) {
                        throw KeePassSourceChangedException("KeePass working copy changed before remote merge")
                    }
                    val remoteBytes = fileSource?.readStable(requireNotNull(stat), remoteSource?.itemId, strings)
                    requirePreflightAllowed(KeePassWritePreflight.evaluateRuntime(
                        currentDatabaseBytes = loaded.sourceRevision.sizeBytes,
                        incomingPayloadBytes = remoteBytes?.size?.toLong() ?: localSource.revision.sizeBytes))
                    val incoming = if (remoteBytes != null) {
                        decodeDatabase(remoteBytes, loaded.credentials, sourceName = "merge-current-remote")
                    } else {
                        decodeDatabase(input = localSource.openStream(), credentials = loaded.credentials,
                            header = localSource.header, sourceName = "merge-current")
                    }
                    val merged = takagi.ru.monica.keepass.KeePassDatabaseSynchronizer.merge(loaded.keePassDatabase, incoming)
                    encodeDatabaseArtifact(merged.database).use { artifact ->
                        decodeDatabase(input = artifact.file.inputStream(), credentials = loaded.credentials,
                            header = readFileHeader(artifact.file))
                        requireCurrentSession()
                        openDatabaseStreamSource(registration).use { current ->
                            if (current.revision != localSource.revision) throw KeePassSourceChangedException("KeePass source changed during merge")
                            current.openStream().use { recoveryStore.create(databaseId, it) }
                        }
                        // Keep both sides recoverable when the file no longer holds our baseline.
                        if (localSource.revision != loaded.sourceRevision) {
                            encodeDatabaseArtifact(loaded.keePassDatabase).use { baseline ->
                                baseline.file.inputStream().use { recoveryStore.create(databaseId, it) }
                            }
                        }
                        if (remoteBytes != null) recoveryStore.create(databaseId, remoteBytes)
                        requireCurrentSession()
                        openDatabaseStreamSource(registration).use { current ->
                            if (current.revision != localSource.revision) throw KeePassSourceChangedException("KeePass source changed before merge write")
                        }
                        if (fileSource != null) {
                            val pendingRepository = keePassPendingChangeRepository()
                            val pendingIds = pendingRepository.getUnfinishedChangesByDatabase(databaseId).map { it.id }
                            val bytes = artifact.readBytes()
                            val writeResult = fileSource.writeWithSessionCheck(bytes, requireNotNull(remoteVersion)) {
                                val sourceId = requireNotNull(registration.sourceId)
                                check(remoteDb.keepassRemoteSourceDao().getSourceById(sourceId) == remoteSource) {
                                    "KeePass remote source configuration changed"
                                }
                                requireCurrentSession()
                            }
                            val verified = verifyRemoteKdbxWrite(database = registration, fileSource = fileSource,
                                credentials = loaded.credentials, expectedBytes = bytes,
                                expectedRevision = artifact.revision, sourceLabel = "merge-current", receipt = writeResult)
                            // The upload may have finished while locking. Keep disk/cache sync
                            // bookkeeping, but never restore an unlocked in-memory session.
                            withContext(NonCancellable) {
                                writeInternalRelative(requireNotNull(registration.workingCopyPath), verified.bytes)
                                writeInternalRelative(requireNotNull(registration.cacheCopyPath), verified.bytes)
                                remoteDb.withTransaction {
                                    updateRemoteSourceBindingIfNeeded(registration, writeResult)
                                    RemoteKeePassSyncService(dao, remoteDb.keepassRemoteSourceDao(),
                                        remoteDb.keepassRemoteSyncStateDao(), strings = strings).markSynchronized(
                                        databaseId, versionToken = writeResult.versionToken, etag = writeResult.etag,
                                        baseHash = verified.hash, workingHash = verified.hash)
                                    pendingRepository.settleConflictChanges(databaseId, pendingIds, discardLocalChanges = false)
                                }
                            }
                        } else if (registration.resolvedActiveStorageLocation() == KeePassStorageLocation.INTERNAL) {
                            writeInternal(registration, artifact.file)
                        } else {
                            writeExternal(registration, artifact.file, artifact.revision, localSource.revision)
                        }
                        requireCurrentSession()
                        synchronized(loadedDatabaseCache) {
                            check(loadedDatabaseCache[databaseId] === previous &&
                                takagi.ru.monica.security.SessionManager.isUnlocked.value &&
                                (nativeLockVersions.value[databaseId] ?: 0L) == lockVersion) { "KeePass session changed after merge" }
                            cachePersistedDatabase(registration, loaded.credentials, merged.database,
                                artifact.revision, null, null, recordCountScope)
                        }
                    }
                    merged.equalTimeConflicts
                }
            }
        }

    private fun registrationFields(database: LocalKeePassDatabase) = with(database) {
        listOf(filePath, storageLocation, sourceType, sourceId, openMode, workingCopyPath, cacheCopyPath,
            keyFileUri, keyFileInternalPath, keyFileFingerprint, encryptedPassword)
    }

    private fun sameNativeSourceConfiguration(a: LocalKeePassDatabase, b: LocalKeePassDatabase): Boolean =
        registrationFields(a) == registrationFields(b)

    private fun registrationDigest(database: LocalKeePassDatabase): String = fieldsDigest(registrationFields(database))

    internal suspend fun workingBinding(database: LocalKeePassDatabase): String {
        val source = requireNotNull(PasswordDatabase.getDatabase(context).keepassRemoteSourceDao()
            .getSourceById(requireNotNull(database.sourceId)))
        return fieldsDigest(registrationFields(database) + with(source) {
            listOf(id, providerType, baseUrl, accountId, driveId, itemId, remotePath, remoteParentPath, usernameEncrypted, tokenRef)
        })
    }

    private fun fieldsDigest(fields: List<Any?>): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        for (field in fields) {
            val bytes = field?.toString()?.toByteArray(Charsets.UTF_8)
            digest.update(java.nio.ByteBuffer.allocate(4).putInt(bytes?.size ?: -1).array())
            if (bytes != null) digest.update(bytes)
        }
        return java.util.Base64.getEncoder().encodeToString(digest.digest())
    }

    internal suspend fun synchronizeNativeDatabaseFrom(
        databaseId: Long, sourceUri: Uri, sourcePassword: String, sourceKeyFileUri: Uri?, expectedRevision: String,
    ): Int = withContext(Dispatchers.IO) {
        accessPolicy.requireWritable(databaseId)
        val sourceCredentials = buildCredentialsFromRaw(sourcePassword, sourceKeyFileUri)
        openUriStreamSource(sourceUri, "Unable to read the KeePass source database").use { source ->
            requirePreflightAllowed(KeePassWritePreflight.evaluateRuntime(
                currentDatabaseBytes = loadDatabase(databaseId).sourceRevision.sizeBytes,
                incomingPayloadBytes = source.revision.sizeBytes))
            val (incoming, _) = decodeDatabaseWithFallback(source, sourceCredentials, "synchronize-from", sourceUri.lastPathSegment)
            withDatabaseMutationLocks(listOf(databaseId)) {
                val loaded = loadDatabase(databaseId)
                assertNativeRevision(expectedRevision, loaded.nativeSession.value.revisionToken)
                val merged = takagi.ru.monica.keepass.KeePassDatabaseSynchronizer.merge(loaded.keePassDatabase, incoming)
                openDatabaseStreamSource(loaded.database).use { current ->
                    if (current.revision != loaded.sourceRevision) throw KeePassSourceChangedException("KeePass source changed before merge")
                    current.openStream().use { recoveryStore.create(databaseId, it) }
                }
                writeDatabase(database = loaded.database, credentials = loaded.credentials,
                    keePassDatabase = merged.database, sourceEtag = loaded.sourceEtag,
                    sourceLastModified = loaded.sourceLastModified, expectedSourceRevision = loaded.sourceRevision)
                merged.equalTimeConflicts
            }
        }
    }

    internal suspend fun saveNativeDatabaseCopy(
        databaseId: Long,
        destinationUri: Uri
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val database = dao.getDatabaseById(databaseId)
                ?: throw IllegalArgumentException("KeePass database not found: $databaseId")
            openDatabaseStreamSource(database).use { source ->
                source.openStream().use { input ->
                    writeUriCopyVerified(destinationUri, input, source.revision)
                }
            }
            Result.success(Unit)
        } catch (error: Exception) {
            Result.failure(normalizeError(error))
        }
    }

    internal suspend fun mergeNativeDatabaseFrom(
        databaseId: Long,
        sourceUri: Uri,
        sourcePassword: String,
        sourceKeyFileUri: Uri?,
        targetGroupUuid: UUID,
        expectedRevisionToken: String
    ): Result<KeePassNativeBrowserSnapshot> = withContext(Dispatchers.IO) {
        try {
            accessPolicy.requireWritable(databaseId)
            val sourceCredentials = buildCredentialsFromRaw(sourcePassword, sourceKeyFileUri)
            val source = openUriStreamSource(
                sourceUri,
                "Unable to read the KeePass source database",
            )
            source.use {
                val preflight = KeePassWritePreflight.evaluateRuntime(
                    currentDatabaseBytes = loadDatabase(databaseId).sourceRevision.sizeBytes,
                    incomingPayloadBytes = source.revision.sizeBytes,
                )
                requirePreflightAllowed(preflight)
                val (sourceDatabase, _) = decodeDatabaseWithFallback(
                    source = source,
                    credentialsResolution = sourceCredentials,
                    sourceLabel = "merge-from",
                    sourceName = sourceUri.lastPathSegment,
                )
            val registration = dao.getDatabaseById(databaseId)
                ?: throw IllegalArgumentException("KeePass database not found: $databaseId")
            openDatabaseStreamSource(registration).use { current ->
                current.openStream().use { input -> recoveryStore.create(databaseId, input) }
            }
            mutateDatabase(databaseId) { loaded ->
                assertNativeRevision(expectedRevisionToken, loaded.nativeSession.value.revisionToken)
                requireUniqueNativeGroup(loaded.nativeSession.value, targetGroupUuid)
                MutationPlan(
                    updatedDatabase = KeePassNativeDatabaseMerge.mergeFrom(
                        loaded.keePassDatabase,
                        sourceDatabase,
                        targetGroupUuid
                    ),
                    result = Unit
                )
            }
            Result.success(openNativeBrowser(databaseId).getOrThrow())
            }
        } catch (error: Exception) {
            Result.failure(normalizeError(error))
        }
    }

    private suspend fun applyNativeEntryChange(
        databaseId: Long,
        entryUuid: UUID,
        expectedRevisionToken: String,
        buildChangeSet: (Entry) -> KeePassChangeSet
    ): Result<KeePassNativeEntryRecord> = withContext(Dispatchers.IO) {
        try {
            mutateDatabase(databaseId) { loaded ->
                assertNativeRevision(
                    expectedRevisionToken = expectedRevisionToken,
                    actualRevisionToken = loaded.nativeSession.value.revisionToken,
                    entryUuid = entryUuid
                )
                val current = requireUniqueNativeEntry(loaded.nativeSession.value, entryUuid).entry
                val changeSet = buildChangeSet(current)
                MutationPlan(
                    updatedDatabase = KeePassChangeSetApplier().apply(
                        loaded.keePassDatabase,
                        changeSet
                    ).updatedDatabase,
                    result = Unit,
                    beforeRemoteUpload = { database, workingRevision ->
                        enqueuePendingChangeSetsIfRemote(database, listOf(changeSet), workingRevision)
                    }
                )
            }
            val browser = loadDatabase(databaseId).nativeBrowser.value
            val identity = KeePassNativeEntryIdentity(databaseId, entryUuid)
            val records = browser.entriesByIdentity[identity].orEmpty()
            if (records.size != 1) {
                throw IllegalStateException("KeePass entry identity is ambiguous after mutation: $entryUuid")
            }
            Result.success(records.single())
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    private fun assertNativeRevision(
        expectedRevisionToken: String,
        actualRevisionToken: String,
        entryUuid: UUID? = null
    ) {
        if (expectedRevisionToken.isBlank() || expectedRevisionToken != actualRevisionToken) {
            throw KeePassChangeConflictException(
                changeId = "native-editor",
                entryUuid = entryUuid?.toString(),
                reason = "Database changed after the native editor was opened"
            )
        }
    }

    private fun requireUniqueNativeEntry(
        session: KeePassNativeSession,
        entryUuid: UUID
    ): takagi.ru.monica.keepass.KeePassNativeEntryNode {
        val identity = KeePassNativeEntryIdentity(session.databaseId, entryUuid)
        val nodes = session.entriesByIdentity[identity].orEmpty()
        if (nodes.isEmpty()) throw NoSuchElementException("KeePass entry not found: $entryUuid")
        if (nodes.size != 1) throw IllegalStateException("KeePass entry UUID is duplicated: $entryUuid")
        return nodes.single()
    }

    private fun requireUniqueNativeGroup(
        session: KeePassNativeSession,
        groupUuid: UUID
    ): takagi.ru.monica.keepass.KeePassNativeGroupNode {
        val identity = KeePassNativeGroupIdentity(session.databaseId, groupUuid)
        val nodes = session.groupsByIdentity[identity].orEmpty()
        if (nodes.isEmpty()) throw NoSuchElementException("KeePass group not found: $groupUuid")
        if (nodes.size != 1) throw IllegalStateException("KeePass group UUID is duplicated: $groupUuid")
        return nodes.single()
    }

    private suspend fun loadUniqueNativeGroupRecord(
        databaseId: Long,
        groupUuid: UUID
    ): KeePassNativeGroupRecord {
        val browser = loadDatabase(databaseId).nativeBrowser.value
        val records = browser.groupsByIdentity[KeePassNativeGroupIdentity(databaseId, groupUuid)].orEmpty()
        if (records.size != 1) {
            throw IllegalStateException("KeePass group identity is ambiguous after mutation: $groupUuid")
        }
        return records.single()
    }

    private suspend fun loadUniqueNativeEntryRecord(
        databaseId: Long,
        entryUuid: UUID
    ): KeePassNativeEntryRecord {
        val browser = loadDatabase(databaseId).nativeBrowser.value
        val records = browser.entriesByIdentity[KeePassNativeEntryIdentity(databaseId, entryUuid)].orEmpty()
        if (records.size != 1) {
            throw IllegalStateException("KeePass entry identity is ambiguous after mutation: $entryUuid")
        }
        return records.single()
    }

    internal suspend fun projectionRefreshDecision(
        databaseId: Long,
        kind: KeePassProjectionKind,
        forceRefresh: Boolean = false
    ): Result<KeePassProjectionRefreshDecision> = withContext(Dispatchers.IO) {
        try {
            val revisionToken = loadDatabase(databaseId).nativeSession.value.revisionToken
            Result.success(
                KeePassProjectionRefreshDecision(
                    revisionToken = revisionToken,
                    needsRefresh = forceRefresh || projectionIndexGate.needsRefresh(
                        databaseId = databaseId,
                        revisionToken = revisionToken,
                        kind = kind
                    )
                )
            )
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    internal fun markProjectionIndexed(
        databaseId: Long,
        revisionToken: String,
        kinds: Set<KeePassProjectionKind>
    ) {
        projectionIndexGate.markIndexed(databaseId, revisionToken, kinds)
    }

    suspend fun copyNativeEntry(
        sourceDatabaseId: Long,
        sourceEntryUuid: String,
        targetDatabaseId: Long,
        targetGroupPath: String? = null,
        targetEntryUuid: String? = null
    ): Result<KeePassNativeEntryTransferResult> {
        return transferNativeEntry(
            sourceDatabaseId = sourceDatabaseId,
            sourceEntryUuid = sourceEntryUuid,
            targetDatabaseId = targetDatabaseId,
            targetGroupPath = targetGroupPath,
            targetEntryUuid = targetEntryUuid,
            moveSource = false
        )
    }

    suspend fun moveNativeEntry(
        sourceDatabaseId: Long,
        sourceEntryUuid: String,
        targetDatabaseId: Long,
        targetGroupPath: String? = null
    ): Result<KeePassNativeEntryTransferResult> {
        return transferNativeEntry(
            sourceDatabaseId = sourceDatabaseId,
            sourceEntryUuid = sourceEntryUuid,
            targetDatabaseId = targetDatabaseId,
            targetGroupPath = targetGroupPath,
            targetEntryUuid = sourceEntryUuid,
            moveSource = true
        )
    }

    private suspend fun transferNativeEntry(
        sourceDatabaseId: Long,
        sourceEntryUuid: String,
        targetDatabaseId: Long,
        targetGroupPath: String?,
        targetEntryUuid: String?,
        moveSource: Boolean
    ): Result<KeePassNativeEntryTransferResult> = withContext(Dispatchers.IO) {
        val sourceUuid = parseUuid(sourceEntryUuid)
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid source entry uuid"))
        val resolvedTargetUuid = if (moveSource) {
            sourceUuid
        } else {
            targetEntryUuid?.takeIf { it.isNotBlank() }?.let { requested ->
                parseUuid(requested)
                    ?: return@withContext Result.failure(IllegalArgumentException("Invalid target entry uuid"))
            } ?: UUID.randomUUID()
        }

        try {
            val result = withDatabaseMutationLocks(listOf(sourceDatabaseId, targetDatabaseId)) {
                val cachedSource = getCachedLoadedDatabase(sourceDatabaseId) ?: loadDatabase(sourceDatabaseId)
                // Verify against persisted KDBX values, whose timestamps have format-defined precision.
                val sourceLoaded = openDatabaseStreamSource(cachedSource.database).use { source ->
                    check(source.revision == cachedSource.sourceRevision) { "Source changed before transfer." }
                    cachedSource.copy(keePassDatabase = decodeDatabase(source.openStream(), cachedSource.credentials,
                        source.header, cachedSource.database.resolvedActiveFilePath()))
                }
                val targetLoaded = if (sourceDatabaseId == targetDatabaseId) {
                    sourceLoaded
                } else {
                    getCachedLoadedDatabase(targetDatabaseId) ?: loadDatabase(targetDatabaseId)
                }
                val targetGroupUuid = resolveNativeTargetGroupUuid(
                    database = targetLoaded.keePassDatabase,
                    groupPath = targetGroupPath
                )
                if (sourceDatabaseId != targetDatabaseId) {
                    takagi.ru.monica.keepass.KeePassTransferReferences.requireTransfer(
                        sourceLoaded.keePassDatabase.content.group, setOf(sourceUuid), moveSource)
                }
                val payload = KeePassLosslessTransfer.captureEntry(
                    sourceDatabase = sourceLoaded.keePassDatabase,
                    sourceEntryUuid = sourceUuid,
                    targetEntryUuid = resolvedTargetUuid
                )
                val transferResult = KeePassNativeEntryTransferResult(
                    sourceDatabaseId = sourceDatabaseId,
                    sourceEntryUuid = sourceUuid.toString(),
                    targetDatabaseId = targetDatabaseId,
                    targetEntryUuid = resolvedTargetUuid.toString(),
                    targetGroupUuid = targetGroupUuid.toString(),
                    moved = moveSource
                )

                if (sourceDatabaseId == targetDatabaseId) {
                    val updatedDatabase = if (moveSource) {
                        KeePassLosslessTransfer.relocateEntry(
                            database = sourceLoaded.keePassDatabase,
                            sourceEntryUuid = sourceUuid,
                            targetGroupUuid = targetGroupUuid
                        )
                    } else {
                        KeePassLosslessTransfer.insertEntry(
                            targetDatabase = targetLoaded.keePassDatabase,
                            targetGroupUuid = targetGroupUuid,
                            payload = payload
                        )
                    }
                    if (updatedDatabase != sourceLoaded.keePassDatabase) {
                        writeDatabase(
                            database = sourceLoaded.database,
                            credentials = sourceLoaded.credentials,
                            keePassDatabase = updatedDatabase,
                            sourceEtag = sourceLoaded.sourceEtag,
                            sourceLastModified = sourceLoaded.sourceLastModified,
                            expectedSourceRevision = sourceLoaded.sourceRevision
                        )
                        updateStoredEntryCount(sourceLoaded.database.id, updatedDatabase)
                    }
                    verifyNativeEntryPersisted(
                        loaded = sourceLoaded,
                        targetGroupUuid = targetGroupUuid,
                        payload = payload
                    )
                    return@withDatabaseMutationLocks transferResult
                }

                KeePassTargetFirstTransfer.execute(
                    persistTarget = {
                        val updatedTarget = KeePassLosslessTransfer.insertEntry(
                            targetDatabase = targetLoaded.keePassDatabase,
                            targetGroupUuid = targetGroupUuid,
                            payload = payload
                        )
                        writeDatabase(
                            database = targetLoaded.database,
                            credentials = targetLoaded.credentials,
                            keePassDatabase = updatedTarget,
                            sourceEtag = targetLoaded.sourceEtag,
                            sourceLastModified = targetLoaded.sourceLastModified,
                            expectedSourceRevision = targetLoaded.sourceRevision
                        )
                        updateStoredEntryCount(targetLoaded.database.id, updatedTarget)
                        transferResult
                    },
                    verifyTarget = {
                        verifyNativeEntryPersisted(
                            loaded = targetLoaded,
                            targetGroupUuid = targetGroupUuid,
                            payload = payload
                        )
                        requireRemoteTargetSynchronized(targetLoaded.database)
                    },
                    removeSource = {
                        if (moveSource) {
                            check(takagi.ru.monica.security.SessionManager.isUnlocked.value) { "The vault is locked; both copies were retained." }
                            val updatedSource = KeePassLosslessTransfer.removeEntry(
                                sourceDatabase = sourceLoaded.keePassDatabase,
                                sourceEntryUuid = sourceUuid
                            )
                            writeDatabase(
                                database = sourceLoaded.database,
                                credentials = sourceLoaded.credentials,
                                keePassDatabase = updatedSource,
                                sourceEtag = sourceLoaded.sourceEtag,
                                sourceLastModified = sourceLoaded.sourceLastModified,
                                expectedSourceRevision = sourceLoaded.sourceRevision
                            )
                            updateStoredEntryCount(sourceLoaded.database.id, updatedSource)
                        }
                    }
                )
            }
            Result.success(result)
        } catch (e: Exception) {
            invalidateLoadedDatabaseCache(sourceDatabaseId)
            invalidateLoadedDatabaseCache(targetDatabaseId)
            Result.failure(normalizeError(e))
        }
    }

    private fun resolveNativeTargetGroupUuid(
        database: KeePassDatabase,
        groupPath: String?
    ): UUID {
        val resolvedPath = groupPath?.trim()?.takeIf { it.isNotBlank() }
            ?: return database.content.group.uuid
        return findGroupUuidByPath(
            group = database.content.group,
            currentPathKey = null,
            targetPathKey = resolvedPath
        ) ?: throw IllegalArgumentException("KeePass target group not found: $resolvedPath")
    }

    /** A single write for the reviewed batch; verify the bytes reopened from the target, before
     * the caller may remove a source. Never opens an unselected/locked target or uploads to a mirror. */
    internal suspend fun writeReviewedLocalHistory(
        databaseId: Long,
        expectedRevision: String,
        groupUuid: UUID,
        entries: List<Pair<PasswordEntry, List<Pair<String, Long>>>>,
        checkActive: () -> Unit,
        finishVerified: suspend () -> Unit,
    ) = withContext(Dispatchers.IO) {
        withDatabaseMutationLocks(listOf(databaseId)) {
            checkActive()
            val loaded = checkNotNull(getCachedLoadedDatabase(databaseId)) { "Unlock the destination first" }
            check(!loaded.database.isRemoteSource() &&
                loaded.database.resolvedActiveStorageLocation() == KeePassStorageLocation.INTERNAL)
            accessPolicy.requireWritable(databaseId)
            check(loaded.sourceRevision.sha256 == expectedRevision)
            val payloads = entries.map { (draft, rows) ->
                // KeePass stores times to whole seconds. Normalize before comparing the full entry
                // after reopen, and retain each original millisecond timestamp in its protected row.
                val created = java.time.Instant.ofEpochSecond(Math.floorDiv(draft.createdAt.time, 1000L))
                val changed = java.time.Instant.ofEpochSecond(Math.floorDiv(draft.updatedAt.time, 1000L))
                val base = buildEntry(draft, draft.password, emptyList()).copy(
                    times = app.keemobile.kotpass.models.TimeData(created, changed, changed, changed, null)
                )
                val entry = base.copy(history = rows.map { (password, millis) ->
                    takagi.ru.monica.keepass.KeePassTransferredHistory.version(base, password, millis)
                })
                KeePassNativeEntryTransferPayload(entry, groupUuid, emptyMap(), emptyMap())
            }
            var updated = loaded.keePassDatabase
            for (payload in payloads) {
                check(findEntryByUuid(updated.content.group, payload.entry.uuid) == null)
                updated = KeePassLosslessTransfer.insertEntry(updated, groupUuid, payload)
            }
            checkActive()
            writeDatabase(loaded.database, loaded.credentials, updated, loaded.sourceEtag,
                loaded.sourceLastModified, loaded.sourceRevision, checkWriteAuthorization = checkActive,
                verifySourceBeforeWrite = true)
            val reopened = openDatabaseStreamSource(loaded.database).use { source ->
                decodeDatabase(source.openStream(), loaded.credentials, source.header,
                    sourceName = loaded.database.resolvedActiveFilePath())
            }
            val persisted = collectEntryContexts(reopened).first.groupBy { it.entry.uuid }
            for (payload in payloads) {
                val target = persisted[payload.entry.uuid]?.singleOrNull()
                check(target != null && target.groupUuid == groupUuid &&
                    KeePassLosslessTransfer.entriesEquivalent(payload.entry, target.entry)) {
                    "Destination password and history could not be verified; originals were retained"
                }
            }
            checkActive()
            dao.updateEntryCount(databaseId, countEntries(reopened.content.group))
            finishVerified()
        }
    }

    private suspend fun verifyNativeEntryPersisted(
        loaded: LoadedDatabase,
        targetGroupUuid: UUID,
        payload: KeePassNativeEntryTransferPayload
    ) {
        val persistedDatabase = openDatabaseStreamSource(loaded.database).use { source ->
            decodeDatabase(
                input = source.openStream(),
                credentials = loaded.credentials,
                header = source.header,
                sourceName = loaded.database.resolvedActiveFilePath(),
            )
        }
        val persistedContext = collectEntryContexts(persistedDatabase).first
            .firstOrNull { it.entry.uuid == payload.entry.uuid }
            ?: throw IOException("KeePass target entry verification failed: ${payload.entry.uuid}")
        if (persistedContext.groupUuid != targetGroupUuid ||
            !KeePassLosslessTransfer.entriesEquivalent(payload.entry, persistedContext.entry)
        ) {
            throw IOException("KeePass target entry content verification failed: ${payload.entry.uuid}")
        }
        payload.binaryPool.forEach { (hash, expected) ->
            val actual = persistedDatabase.binaries[hash]
                ?: throw IOException("KeePass target binary verification failed: $hash")
            if (actual.memoryProtection != expected.memoryProtection ||
                !actual.rawContent.contentEquals(expected.rawContent)
            ) {
                throw IOException("KeePass target binary content verification failed: $hash")
            }
        }
        payload.customIcons.forEach { (uuid, expected) ->
            val actual = persistedDatabase.content.meta.customIcons[uuid]
                ?: throw IOException("KeePass target custom icon verification failed: $uuid")
            if (!actual.data.contentEquals(expected.data) ||
                actual.name != expected.name ||
                actual.lastModified != expected.lastModified
            ) {
                throw IOException("KeePass target custom icon content verification failed: $uuid")
            }
        }
    }

    private suspend fun requireRemoteTargetSynchronized(database: LocalKeePassDatabase) {
        if (!database.isRemoteSource()) return
        val state = PasswordDatabase.getDatabase(context)
            .keepassRemoteSyncStateDao()
            .getState(database.id)
            ?: throw IOException("KeePass remote target has no verified synchronization state")
        if (state.hasLocalChanges ||
            state.hasRemoteChanges ||
            state.syncPhase != KeePassSyncPhase.IDLE ||
            state.failureCode != null
        ) {
            throw IOException(
                state.failureMessage
                    ?: "KeePass remote target is pending synchronization; source entry was retained"
            )
        }
    }

    private suspend fun updateStoredEntryCount(databaseId: Long, database: KeePassDatabase) {
        dao.updateEntryCount(databaseId, countEntries(database.content.group))
    }

    // ================================================================
    // Attachment API（供 takagi.ru.monica.attachments.executor 使用）
    //
    // 对应 .kiro/specs/monica-android-attachments Requirement 6。
    // 所有方法都通过既有的 `mutateDatabase` / `loadDatabase` 通道，不另起 IO 路径，
    // 以保证 kdbx 保存时机、锁与缓存行为与密码/安全项一致。
    // ================================================================

    /** 附件元数据视图（供 executor 层构造 [takagi.ru.monica.attachments.model.Attachment] 使用）。 */
    data class KeePassAttachmentInfo(
        val hashHex: String,
        val fileName: String,
        val sizeBytes: Long,
        val memoryProtection: Boolean
    )

    /**
     * 读取某个条目的全部附件元数据（不读字节）。
     *
     * 要求数据库已解锁（即已通过正常流程 load 过）。
     */
    suspend fun readEntryAttachments(
        databaseId: Long,
        entryUuid: String
    ): Result<List<KeePassAttachmentInfo>> = withContext(Dispatchers.IO) {
        try {
            val loaded = loadDatabase(databaseId)
            val targetUuid = parseUuid(entryUuid)
                ?: return@withContext Result.failure(IllegalArgumentException("Invalid entry uuid"))
            val entry = findEntryByUuid(loaded.keePassDatabase.content.group, targetUuid)
                ?: return@withContext Result.failure(NoSuchElementException("Entry not found"))
            val pool = loaded.keePassDatabase.binaries
            val infos = entry.binaries.map { ref ->
                val data = pool[ref.hash]
                KeePassAttachmentInfo(
                    hashHex = ref.hash.hex(),
                    fileName = ref.name,
                    sizeBytes = (data?.rawContent?.size ?: 0).toLong(),
                    memoryProtection = data?.memoryProtection ?: false
                )
            }
            Result.success(infos)
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    /**
     * 读取某个附件的明文字节（kotpass 已在内部处理解压）。
     */
    suspend fun readAttachmentBytes(
        databaseId: Long,
        entryUuid: String,
        hashHex: String
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        try {
            val loaded = loadDatabase(databaseId)
            val targetUuid = parseUuid(entryUuid)
                ?: return@withContext Result.failure(IllegalArgumentException("Invalid entry uuid"))
            val entry = findEntryByUuid(loaded.keePassDatabase.content.group, targetUuid)
                ?: return@withContext Result.failure(NoSuchElementException("Entry not found"))
            val requestedRef = KeePassAttachmentRef.decode(hashHex)
            val matchRef = entry.binaries.firstOrNull {
                it.hash.hex().equals(requestedRef.hashHex, ignoreCase = true) &&
                    (requestedRef.fileName == null || it.name == requestedRef.fileName)
            }
                ?: return@withContext Result.failure(NoSuchElementException("Attachment not found in entry"))
            val data = loaded.keePassDatabase.binaries[matchRef.hash]
                ?: return@withContext Result.failure(NoSuchElementException("Attachment missing in binary pool"))
            // 用 inputStream 读回解压后的明文字节；避免直接访问 BinaryData.content / BinaryData.rawContent
            // 避免不同 kotpass 版本里 abstract property 访问差异带来的符号解析问题。
            val bytes = data.inputStream().use { it.readBytes() }
            Result.success(bytes)
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    /**
     * 为条目新增一个附件：把字节写入 `Meta.binaries` 池（若 hash 已存在则复用），
     * 再把对应 [BinaryReference] 追加到 `Entry.binaries`。
     */
    suspend fun addAttachmentToEntry(
        databaseId: Long,
        entryUuid: String,
        fileName: String,
        bytes: ByteArray,
        memoryProtection: Boolean = false,
        compressed: Boolean = true
    ): Result<KeePassAttachmentInfo> = withContext(Dispatchers.IO) {
        try {
            val targetUuid = parseUuid(entryUuid)
                ?: return@withContext Result.failure(IllegalArgumentException("Invalid entry uuid"))

            val loadedForPreflight = loadDatabase(databaseId)
            requirePreflightAllowed(
                KeePassWritePreflight.evaluateRuntime(
                    currentDatabaseBytes = loadedForPreflight.sourceRevision.sizeBytes,
                    incomingPayloadBytes = bytes.size.toLong()
                )
            )

            val info = mutateDatabase(databaseId) { loaded ->
                val oldDb = loaded.keePassDatabase
                val existingEntry = findEntryByUuid(oldDb.content.group, targetUuid)
                    ?: throw NoSuchElementException("Entry not found")
                val baseFingerprint = buildConflictEntrySignature(existingEntry)

                val binaryData: BinaryData = if (compressed) {
                    BinaryData.Uncompressed(memoryProtection, bytes).toCompressed()
                } else {
                    BinaryData.Uncompressed(memoryProtection, bytes)
                }
                val hash = binaryData.hash

                // 1. 手工替换 Entry.binaries；避开 kotpass 的 inline modifyEntry
                val newRef = BinaryReference(hash = hash, name = fileName)
                val updatedEntry = existingEntry.copy(
                    binaries = existingEntry.binaries + newRef
                )

                // 2. 先更新 Entry 到 Group 树
                val rootRewriter: (Group) -> Group = { root ->
                    treeEditor.updateEntryInGroup(root, targetUuid, updatedEntry)
                }
                val dbWithUpdatedEntry = oldDb.modifyParentGroup(rootRewriter)

                // 3. 再写二进制池（未映射时 put；已存在相同 hash 则复用）
                val updatedDatabase = dbWithUpdatedEntry.modifyBinaries { pool ->
                    if (pool.containsKey(hash)) pool else pool + (hash to binaryData)
                }

                val resultInfo = KeePassAttachmentInfo(
                    hashHex = hash.hex(),
                    fileName = fileName,
                    sizeBytes = bytes.size.toLong(),
                    memoryProtection = memoryProtection
                )
                val changeSet = KeePassChangeSet(
                    databaseId = loaded.database.id,
                    target = KeePassChangeTarget.UNKNOWN_ENTRY,
                    operation = KeePassChangeOperation.ADD_ATTACHMENT,
                    entryUuid = targetUuid.toString(),
                    baseFingerprint = baseFingerprint,
                    attachmentPatch = KeePassAttachmentChangePatch(
                        fileName = fileName,
                        binaryHash = hash.hex(),
                        protected = memoryProtection,
                        compressed = compressed,
                        contentBase64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                    )
                )
                MutationPlan(
                    updatedDatabase = updatedDatabase,
                    result = resultInfo,
                    beforeRemoteUpload = { database, workingRevision ->
                        enqueuePendingChangeSetsIfRemote(database, listOf(changeSet), workingRevision)
                    }
                )
            }
            Result.success(info)
        } catch (e: OutOfMemoryError) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    /**
     * 从条目中删除一个附件；若该 hash 在所有 Entry 里都不再被引用，从 `Meta.binaries` 池释放。
     */
    suspend fun deleteAttachmentFromEntry(
        databaseId: Long,
        entryUuid: String,
        hashHex: String
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val targetUuid = parseUuid(entryUuid)
                ?: return@withContext Result.failure(IllegalArgumentException("Invalid entry uuid"))
            val removed = mutateDatabase(databaseId) { loaded ->
                val oldDb = loaded.keePassDatabase
                val existingEntry = findEntryByUuid(oldDb.content.group, targetUuid)
                    ?: throw NoSuchElementException("Entry not found")
                val baseFingerprint = buildConflictEntrySignature(existingEntry)
                val requestedRef = KeePassAttachmentRef.decode(hashHex)
                val targetRef = existingEntry.binaries
                    .firstOrNull {
                        it.hash.hex().equals(requestedRef.hashHex, ignoreCase = true) &&
                            (requestedRef.fileName == null || it.name == requestedRef.fileName)
                    }
                if (targetRef == null) {
                    return@mutateDatabase MutationPlan(updatedDatabase = oldDb, result = false)
                }
                val updatedEntry = existingEntry.copy(
                    binaries = existingEntry.binaries - targetRef
                )
                val rootRewriter: (Group) -> Group = { root ->
                    treeEditor.updateEntryInGroup(root, targetUuid, updatedEntry)
                }
                val rootReplaced = oldDb.modifyParentGroup(rootRewriter)
                // 判断该 hash 是否还被任何条目引用；不再引用时从池释放。
                val stillReferenced = anyEntryReferencesHash(
                    rootReplaced.content.group,
                    targetRef.hash
                )
                val compacted = if (stillReferenced) {
                    rootReplaced
                } else {
                    rootReplaced.modifyBinaries { pool -> pool - targetRef.hash }
                }
                val binaryData = oldDb.binaries[targetRef.hash]
                val changeSet = KeePassChangeSet(
                    databaseId = loaded.database.id,
                    target = KeePassChangeTarget.UNKNOWN_ENTRY,
                    operation = KeePassChangeOperation.REMOVE_ATTACHMENT,
                    entryUuid = targetUuid.toString(),
                    baseFingerprint = baseFingerprint,
                    attachmentPatch = KeePassAttachmentChangePatch(
                        fileName = targetRef.name,
                        binaryHash = targetRef.hash.hex(),
                        protected = binaryData?.memoryProtection ?: false
                    )
                )
                MutationPlan(
                    updatedDatabase = compacted,
                    result = true,
                    beforeRemoteUpload = { database, workingRevision ->
                        enqueuePendingChangeSetsIfRemote(database, listOf(changeSet), workingRevision)
                    }
                )
            }
            Result.success(removed)
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    /** 仅判断 kdbx 是否已解锁（有 cache 命中），不会触发解密。 */
    fun isDatabaseUnlocked(databaseId: Long): Boolean {
        return synchronized(loadedDatabaseCache) { loadedDatabaseCache.containsKey(databaseId) }
    }

    /** A picker may check registrations, but must never open or decode libraries to list them. */
    internal suspend fun authenticatedKeePassRecord(databaseId: Long): KeePassRecordCountCache.Record? =
        withContext(Dispatchers.IO) {
            val opened = nativeRecordCountCache.current(databaseId) ?: return@withContext null
            val database = dao.getDatabaseById(databaseId)
            if (database == null || registrationDigest(database) != opened.registrationDigest) {
                invalidateChangedRecord(opened)
                return@withContext null
            }
            opened.takeIf { nativeRecordCountCache.current(databaseId) == it }
        }

    /** Only a selected, previously authenticated revision can supply a short-lived comparison reader. */
    internal suspend fun comparisonCredentialReader(
        databaseId: Long,
        checkActive: () -> Unit = {},
    ): (() -> Credentials)? = withContext(Dispatchers.IO) {
        val dataGeneration = SecurityManager.dataReadGeneration.value
        val opened = authenticatedKeePassRecord(databaseId) ?: return@withContext null
        fun checkSession() {
            checkActive()
            check(SecurityManager.dataReadGeneration.value == dataGeneration &&
                nativeRecordCountCache.current(databaseId) == opened) { "KeePass authentication expired" }
        }
        checkSession()
        val credentials = synchronized(loadedDatabaseCache) {
            loadedDatabaseCache[databaseId]?.loaded?.takeIf {
                it.sourceRevision == opened.revision && registrationDigest(it.database) == opened.registrationDigest
            }?.credentials
        } ?: run {
            val database = dao.getDatabaseById(databaseId) ?: return@withContext null
            if (registrationDigest(database) != opened.registrationDigest) return@withContext null
            checkSession()
            val resolution = buildCredentials(database)
            // Preserve legacy key-file variants and interrupted credential transitions after eviction.
            resolution.candidates.singleOrNull()?.credentials ?: openDatabaseStreamSource(database).use { source ->
                check(source.revision == opened.revision) { "KeePass comparison source changed" }
                checkSession()
                decodeDatabaseWithFallback(source, resolution, "comparison", database.resolvedActiveFilePath()).second
            }
        }
        checkSession()
        return@withContext { checkSession(); credentials }
    }

    internal fun isDatabaseReadOnly(databaseId: Long): Boolean = accessPolicy.isReadOnly(databaseId)

    internal fun setDatabaseReadOnly(databaseId: Long, readOnly: Boolean) {
        accessPolicy.setReadOnly(databaseId, readOnly)
    }

    internal fun lockDatabase(databaseId: Long) {
        invalidateProcessCache(databaseId)
        synchronized(nativeLockVersions) {
            val current = nativeLockVersions.value
            nativeLockVersions.value = current + (databaseId to ((current[databaseId] ?: 0L) + 1L))
        }
        // A previous app/domain grant cannot authorize the newly locked library epoch.
        takagi.ru.monica.autofill_ng.auth.AutofillSessionGrants.clear()
    }

    // ================================================================
    // Attachment API end
    // ================================================================

    suspend fun addPasswordEntry(
        databaseId: Long,
        entry: PasswordEntry,
        resolvePassword: (PasswordEntry) -> String,
        forceSyncWrite: Boolean = false,
        customFields: List<KeePassCustomFieldData> = emptyList()
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            mutateDatabase(
                databaseId = databaseId,
                forceSyncWrite = forceSyncWrite
            ) { loaded ->
                val plainPassword = resolvePassword(entry)
                val newEntry = buildEntry(entry, plainPassword, customFields)
                val updatedRoot = treeEditor.addEntryToGroupPath(
                    rootGroup = loaded.keePassDatabase.content.group,
                    groupPath = entry.keepassGroupPath,
                    entry = newEntry
                )
                val updatedDatabase = loaded.keePassDatabase.modifyParentGroup { updatedRoot }
                MutationPlan(updatedDatabase = updatedDatabase, result = Unit)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    suspend fun deletePasswordEntries(
        databaseId: Long,
        entries: List<PasswordEntry>,
        forceSyncWrite: Boolean = false
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val removedCount = mutateDatabase(
                databaseId = databaseId,
                forceSyncWrite = forceSyncWrite
            ) { loaded ->
                val deleteResult = applyEntryStructureChanges(
                    loaded = loaded,
                    targets = entries,
                    targetType = KeePassChangeTarget.PASSWORD,
                    operation = KeePassChangeOperation.PERMANENT_DELETE,
                    matcher = { entry, target, resolutionContext ->
                        matchesPasswordEntry(entry, target, resolutionContext)
                    }
                )
                check(deleteResult.changedCount == entries.size) {
                    strings.get(R.string.keepass_delete_failed_reload)
                }
                MutationPlan(
                    updatedDatabase = deleteResult.database,
                    result = deleteResult.changedCount,
                    beforeRemoteUpload = { database, workingRevision ->
                        enqueuePendingChangeSetsIfRemote(database, deleteResult.changeSets, workingRevision)
                    },
                    afterWrite = { database, writtenDatabase ->
                        dao.updateEntryCount(database.id, countEntries(writtenDatabase.content.group))
                    }
                )
            }
            Result.success(removedCount)
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    suspend fun movePasswordEntriesToRecycleBin(
        databaseId: Long,
        entries: List<PasswordEntry>,
        forceSyncWrite: Boolean = false
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val movedCount = mutateDatabase(
                databaseId = databaseId,
                forceSyncWrite = forceSyncWrite
            ) { loaded ->
                val moveResult = applyEntryStructureChanges(
                    loaded = loaded,
                    targets = entries,
                    targetType = KeePassChangeTarget.PASSWORD,
                    operation = KeePassChangeOperation.MOVE_TO_RECYCLE_BIN,
                    matcher = { entry, target, resolutionContext ->
                        matchesPasswordEntry(entry, target, resolutionContext)
                    }
                )
                check(moveResult.changedCount == entries.size) {
                    strings.get(R.string.keepass_delete_failed_reload)
                }
                MutationPlan(
                    updatedDatabase = moveResult.database,
                    result = moveResult.changedCount,
                    beforeRemoteUpload = { database, workingRevision ->
                        enqueuePendingChangeSetsIfRemote(database, moveResult.changeSets, workingRevision)
                    },
                    afterWrite = { database, writtenDatabase ->
                        dao.updateEntryCount(database.id, countEntries(writtenDatabase.content.group))
                    }
                )
            }
            Result.success(movedCount)
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    suspend fun restorePasswordEntriesFromRecycleBin(
        databaseId: Long,
        entries: List<PasswordEntry>,
        forceSyncWrite: Boolean = false
    ): Result<Map<Long, KeePassRestoreTarget>> = withContext(Dispatchers.IO) {
        try {
            val restoredTargets = mutateDatabase(
                databaseId = databaseId,
                forceSyncWrite = forceSyncWrite
            ) { loaded ->
                val restoreResult = restoreEntriesFromRecycleBin(
                    loaded = loaded,
                    targets = entries,
                    targetType = KeePassChangeTarget.PASSWORD,
                    matcher = { entry, target, resolutionContext ->
                        matchesPasswordEntry(entry, target, resolutionContext)
                    },
                    roomId = { it.id },
                    preferredGroupPath = { it.keepassGroupPath },
                    preferredGroupUuid = { it.keepassGroupUuid }
                )
                MutationPlan(
                    updatedDatabase = restoreResult.database,
                    result = restoreResult.targetsByRoomId,
                    beforeRemoteUpload = { database, workingRevision ->
                        enqueuePendingChangeSetsIfRemote(database, restoreResult.changeSets, workingRevision)
                    },
                    afterWrite = { database, writtenDatabase ->
                        dao.updateEntryCount(database.id, countEntries(writtenDatabase.content.group))
                    }
                )
            }
            Result.success(restoredTargets)
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    suspend fun readSecureItems(
        databaseId: Long,
        allowedTypes: Set<ItemType>? = null
    ): Result<List<KeePassSecureItemData>> = withContext(Dispatchers.IO) {
        try {
            val loaded = loadDatabase(databaseId)
            val keePassDatabase = loaded.keePassDatabase
            val bundle = loaded.projectionBundle.value
            val data = mutableListOf<KeePassSecureItemData>()
            bundle.entries.forEach { context ->
                entryToSecureItemData(
                    entry = context.entry,
                    keePassDatabase = keePassDatabase,
                    databaseId = databaseId,
                    groupPath = context.groupPath,
                    groupUuid = context.groupUuid,
                    isInRecycleBinByMeta = context.isInRecycleBinByMeta,
                    hasRecycleBinMeta = bundle.hasRecycleBinMeta,
                    allowedTypes = allowedTypes,
                    resolutionContext = bundle.resolutionContext
                )?.let(data::add)
            }
            Result.success(data)
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    suspend fun readPasskeyEntries(databaseId: Long): Result<List<PasskeyEntry>> = withContext(Dispatchers.IO) {
        try {
            val bundle = loadDatabase(databaseId).projectionBundle.value
            val data = bundle.entries.mapNotNull { context ->
                entryToPasskey(
                    entry = context.entry,
                    databaseId = databaseId,
                    groupPath = context.groupPath,
                    groupUuid = context.groupUuid,
                    resolutionContext = bundle.resolutionContext
                )
            }
            Result.success(data)
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    suspend fun addOrUpdateSecureItems(
        databaseId: Long,
        items: List<SecureItem>,
        forceSyncWrite: Boolean = false
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val itemsWithPhotoUpdates = items.map { item ->
                item to buildSecureItemPhotoUpdates(item)
            }
            val addedCount = mutateDatabase(
                databaseId = databaseId,
                forceSyncWrite = forceSyncWrite
            ) { loaded ->
                var updatedDatabase = loaded.keePassDatabase
                var addedCount = 0
                val pendingChangeSets = mutableListOf<KeePassChangeSet>()
                itemsWithPhotoUpdates.forEach { (item, photoUpdates) ->
                    val updateResult = updateSecureItemInternal(
                        keePassDatabase = updatedDatabase,
                        databaseId = loaded.database.id,
                        item = item,
                        photoUpdates = photoUpdates
                    )
                    pendingChangeSets += updateResult.changeSets
                    if (updateResult.changed) {
                        updatedDatabase = updateResult.database
                    } else {
                        val newEntry = buildSecureItemEntry(item)
                        buildCreateEntryChangeSet(
                            database = updatedDatabase,
                            databaseId = loaded.database.id,
                            target = KeePassChangeTarget.SECURE_ITEM,
                            entry = newEntry,
                            targetGroupPath = item.keepassGroupPath
                        )?.let { pendingChangeSets += it }
                        val updatedRoot = treeEditor.addEntryToGroupPath(
                            rootGroup = updatedDatabase.content.group,
                            groupPath = item.keepassGroupPath,
                            entry = newEntry
                        )
                        val databaseWithEntry = updatedDatabase.modifyParentGroup { updatedRoot }
                        val photoSync = KeePassSecureItemPhotoAttachments.synchronize(
                            database = databaseWithEntry,
                            entryUuid = newEntry.uuid,
                            itemType = item.itemType,
                            updates = photoUpdates
                        )
                        pendingChangeSets += buildSecureItemPhotoChangeSets(
                            databaseId = loaded.database.id,
                            entryUuid = newEntry.uuid,
                            baseFingerprint = buildConflictEntrySignature(newEntry),
                            changes = photoSync.changes
                        )
                        updatedDatabase = photoSync.database
                        addedCount++
                    }
                }
                MutationPlan(
                    updatedDatabase = updatedDatabase,
                    result = addedCount,
                    beforeRemoteUpload = { database, workingRevision ->
                        enqueuePendingChangeSetsIfRemote(database, pendingChangeSets, workingRevision)
                    }
                )
            }
            Result.success(addedCount)
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    suspend fun addOrUpdatePasskeys(
        databaseId: Long,
        passkeys: List<PasskeyEntry>
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val addedCount = mutateDatabase(databaseId = databaseId) { loaded ->
                var updatedDatabase = loaded.keePassDatabase
                var addedCount = 0
                val pendingChangeSets = mutableListOf<KeePassChangeSet>()
                passkeys.forEach { passkey ->
                    val updateResult = updatePasskeyInternal(
                        keePassDatabase = updatedDatabase,
                        databaseId = loaded.database.id,
                        passkey = passkey
                    )
                    pendingChangeSets += updateResult.changeSets
                    if (updateResult.changed) {
                        updatedDatabase = updateResult.database
                    } else {
                        val newEntry = buildPasskeyEntry(passkey)
                        buildCreateEntryChangeSet(
                            database = updatedDatabase,
                            databaseId = loaded.database.id,
                            target = KeePassChangeTarget.PASSKEY,
                            entry = newEntry,
                            targetGroupPath = passkey.keepassGroupPath
                        )?.let { pendingChangeSets += it }
                        val updatedRoot = treeEditor.addEntryToGroupPath(
                            rootGroup = updatedDatabase.content.group,
                            groupPath = passkey.keepassGroupPath,
                            entry = newEntry
                        )
                        updatedDatabase = updatedDatabase.modifyParentGroup { updatedRoot }
                        addedCount++
                    }
                }
                MutationPlan(
                    updatedDatabase = updatedDatabase,
                    result = addedCount,
                    beforeRemoteUpload = { database, workingRevision ->
                        enqueuePendingChangeSetsIfRemote(database, pendingChangeSets, workingRevision)
                    }
                )
            }
            Result.success(addedCount)
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    suspend fun updateSecureItem(
        databaseId: Long,
        item: SecureItem
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val photoUpdates = buildSecureItemPhotoUpdates(item)
            mutateDatabase(databaseId) { loaded ->
                val updateResult = updateSecureItemInternal(
                    keePassDatabase = loaded.keePassDatabase,
                    databaseId = loaded.database.id,
                    item = item,
                    photoUpdates = photoUpdates
                )
                val pendingChangeSets = updateResult.changeSets.toMutableList()
                val updatedDatabase = if (updateResult.changed) {
                    updateResult.database
                } else {
                    val newEntry = buildSecureItemEntry(item)
                    buildCreateEntryChangeSet(
                        database = loaded.keePassDatabase,
                        databaseId = loaded.database.id,
                        target = KeePassChangeTarget.SECURE_ITEM,
                        entry = newEntry,
                        targetGroupPath = item.keepassGroupPath
                    )?.let { pendingChangeSets += it }
                    val updatedRoot = treeEditor.addEntryToGroupPath(
                        rootGroup = loaded.keePassDatabase.content.group,
                        groupPath = item.keepassGroupPath,
                        entry = newEntry
                    )
                    val databaseWithEntry = loaded.keePassDatabase.modifyParentGroup { updatedRoot }
                    val photoSync = KeePassSecureItemPhotoAttachments.synchronize(
                        database = databaseWithEntry,
                        entryUuid = newEntry.uuid,
                        itemType = item.itemType,
                        updates = photoUpdates
                    )
                    pendingChangeSets += buildSecureItemPhotoChangeSets(
                        databaseId = loaded.database.id,
                        entryUuid = newEntry.uuid,
                        baseFingerprint = buildConflictEntrySignature(newEntry),
                        changes = photoSync.changes
                    )
                    photoSync.database
                }
                MutationPlan(
                    updatedDatabase = updatedDatabase,
                    result = Unit,
                    beforeRemoteUpload = { database, workingRevision ->
                        enqueuePendingChangeSetsIfRemote(database, pendingChangeSets, workingRevision)
                    }
                )
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    suspend fun updatePasskey(
        databaseId: Long,
        passkey: PasskeyEntry
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            mutateDatabase(databaseId) { loaded ->
                val updateResult = updatePasskeyInternal(
                    keePassDatabase = loaded.keePassDatabase,
                    databaseId = loaded.database.id,
                    passkey = passkey
                )
                val pendingChangeSets = updateResult.changeSets.toMutableList()
                val updatedDatabase = if (updateResult.changed) {
                    updateResult.database
                } else {
                    val newEntry = buildPasskeyEntry(passkey)
                    buildCreateEntryChangeSet(
                        database = loaded.keePassDatabase,
                        databaseId = loaded.database.id,
                        target = KeePassChangeTarget.PASSKEY,
                        entry = newEntry,
                        targetGroupPath = passkey.keepassGroupPath
                    )?.let { pendingChangeSets += it }
                    val updatedRoot = treeEditor.addEntryToGroupPath(
                        rootGroup = loaded.keePassDatabase.content.group,
                        groupPath = passkey.keepassGroupPath,
                        entry = newEntry
                    )
                    loaded.keePassDatabase.modifyParentGroup { updatedRoot }
                }
                MutationPlan(
                    updatedDatabase = updatedDatabase,
                    result = Unit,
                    beforeRemoteUpload = { database, workingRevision ->
                        enqueuePendingChangeSetsIfRemote(database, pendingChangeSets, workingRevision)
                    }
                )
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    suspend fun resolveRestoreTarget(
        databaseId: Long,
        preferredGroupPath: String?,
        preferredGroupUuid: String? = null
    ): Result<KeePassRestoreTarget> = withContext(Dispatchers.IO) {
        try {
            val (_, _, keePassDatabase) = loadDatabase(databaseId)
            val groupContextIndex = buildGroupTraversalContextIndex(keePassDatabase)
            val preferredUuid = parseUuid(preferredGroupUuid)
            if (preferredUuid != null) {
                val preferredContext = groupContextIndex[preferredUuid]
                if (preferredContext != null) {
                    val preferredInRecycle = preferredContext.isInRecycleBinByMeta
                    if (!preferredInRecycle) {
                        return@withContext Result.success(
                            KeePassRestoreTarget(
                                groupPath = preferredContext.pathKey,
                                groupUuid = preferredContext.groupUuid.toString()
                            )
                        )
                    }
                }
            }
            if (preferredGroupPath.isNullOrBlank()) {
                return@withContext Result.success(KeePassRestoreTarget(groupPath = null, groupUuid = null))
            }
            val recycleBinUuid = resolveRecycleBinUuid(keePassDatabase.content.meta)
            if (recycleBinUuid != null) {
                val inRecycleByMeta = isGroupPathInRecycleBinByMeta(
                    group = keePassDatabase.content.group,
                    currentPathKey = null,
                    targetPathKey = preferredGroupPath,
                    recycleBinUuid = recycleBinUuid,
                    parentInRecycleBin = false
                )
                if (inRecycleByMeta != null) {
                    val resolvedPath = if (inRecycleByMeta) null else preferredGroupPath
                    val resolvedUuid = resolvedPath?.let {
                        findGroupUuidByPath(
                            group = keePassDatabase.content.group,
                            currentPathKey = null,
                            targetPathKey = it
                        )?.toString()
                    }
                    return@withContext Result.success(
                        KeePassRestoreTarget(
                            groupPath = resolvedPath,
                            groupUuid = resolvedUuid
                        )
                    )
                }
            }
            Result.success(
                KeePassRestoreTarget(
                    groupPath = preferredGroupPath,
                    groupUuid = findGroupUuidByPath(
                        group = keePassDatabase.content.group,
                        currentPathKey = null,
                        targetPathKey = preferredGroupPath
                    )?.toString()
                )
            )
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    suspend fun resolveRestoreTargetForPassword(
        databaseId: Long,
        target: PasswordEntry
    ): Result<KeePassRestoreTarget> = withContext(Dispatchers.IO) {
        try {
            val (_, _, keePassDatabase) = loadDatabase(databaseId)
            val groupContextIndex = buildGroupTraversalContextIndex(keePassDatabase)
            val (entries, hasRecycleBinMeta) = collectEntryContexts(keePassDatabase)
            val resolutionContext = KeePassFieldReferenceResolver.buildContext(entries.map { it.entry })
            val matched = entries.firstOrNull { context ->
                matchesPasswordEntry(context.entry, target, resolutionContext)
            }
                ?: return@withContext resolveRestoreTarget(
                    databaseId = databaseId,
                    preferredGroupPath = target.keepassGroupPath,
                    preferredGroupUuid = target.keepassGroupUuid
                )
            Result.success(
                resolveRestoreTargetFromEntryContext(
                    entryContext = matched,
                    hasRecycleBinMeta = hasRecycleBinMeta,
                    groupContextIndex = groupContextIndex
                )
            )
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    suspend fun resolveRestoreGroupPathForPassword(
        databaseId: Long,
        target: PasswordEntry
    ): Result<String?> = withContext(Dispatchers.IO) {
        resolveRestoreTargetForPassword(databaseId, target).map { it.groupPath }
    }

    suspend fun resolveRestoreTargetForSecureItem(
        databaseId: Long,
        target: SecureItem
    ): Result<KeePassRestoreTarget> = withContext(Dispatchers.IO) {
        try {
            val (_, _, keePassDatabase) = loadDatabase(databaseId)
            val groupContextIndex = buildGroupTraversalContextIndex(keePassDatabase)
            val (entries, hasRecycleBinMeta) = collectEntryContexts(keePassDatabase)
            val resolutionContext = KeePassFieldReferenceResolver.buildContext(entries.map { it.entry })
            val matched = entries.firstOrNull { context ->
                matchesSecureItemEntry(context.entry, target, resolutionContext)
            }
                ?: return@withContext resolveRestoreTarget(
                    databaseId = databaseId,
                    preferredGroupPath = target.keepassGroupPath,
                    preferredGroupUuid = target.keepassGroupUuid
                )
            Result.success(
                resolveRestoreTargetFromEntryContext(
                    entryContext = matched,
                    hasRecycleBinMeta = hasRecycleBinMeta,
                    groupContextIndex = groupContextIndex
                )
            )
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    suspend fun resolveRestoreGroupPathForSecureItem(
        databaseId: Long,
        target: SecureItem
    ): Result<String?> = withContext(Dispatchers.IO) {
        resolveRestoreTargetForSecureItem(databaseId, target).map { it.groupPath }
    }

    suspend fun deleteSecureItems(
        databaseId: Long,
        items: List<SecureItem>,
        forceSyncWrite: Boolean = false
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val removedCount = mutateDatabase(
                databaseId = databaseId,
                forceSyncWrite = forceSyncWrite
            ) { loaded ->
                val deleteResult = applyEntryStructureChanges(
                    loaded = loaded,
                    targets = items,
                    targetType = KeePassChangeTarget.SECURE_ITEM,
                    operation = KeePassChangeOperation.PERMANENT_DELETE,
                    matcher = { entry, target, resolutionContext ->
                        matchesSecureItemEntry(entry, target, resolutionContext)
                    }
                )
                check(deleteResult.changedCount == items.size) {
                    strings.get(R.string.keepass_delete_failed_reload)
                }
                MutationPlan(
                    updatedDatabase = deleteResult.database,
                    result = deleteResult.changedCount,
                    beforeRemoteUpload = { database, workingRevision ->
                        enqueuePendingChangeSetsIfRemote(database, deleteResult.changeSets, workingRevision)
                    },
                    afterWrite = { database, writtenDatabase ->
                        dao.updateEntryCount(database.id, countEntries(writtenDatabase.content.group))
                    }
                )
            }
            Result.success(removedCount)
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    suspend fun deletePasskeys(
        databaseId: Long,
        passkeys: List<PasskeyEntry>
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val removedCount = mutateDatabase(databaseId = databaseId) { loaded ->
                val deleteResult = applyEntryStructureChanges(
                    loaded = loaded,
                    targets = passkeys,
                    targetType = KeePassChangeTarget.PASSKEY,
                    operation = KeePassChangeOperation.MOVE_TO_RECYCLE_BIN,
                    matcher = { entry, target, resolutionContext ->
                        entry.binaries.isEmpty() && entry.fields.all { (name, value) ->
                            KeePassFieldRegistry.isPasskeyEntryOverlayField(name) &&
                                (name != "Password" || value.content.isEmpty())
                        } && matchesPasskeyEntry(entry, target, resolutionContext)
                    }
                )
                MutationPlan(
                    updatedDatabase = deleteResult.database,
                    result = deleteResult.changedCount,
                    beforeRemoteUpload = { database, workingRevision ->
                        enqueuePendingChangeSetsIfRemote(database, deleteResult.changeSets, workingRevision)
                    },
                    afterWrite = { database, writtenDatabase ->
                        dao.updateEntryCount(database.id, countEntries(writtenDatabase.content.group))
                    }
                )
            }
            Result.success(removedCount)
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    suspend fun moveSecureItemsToRecycleBin(
        databaseId: Long,
        items: List<SecureItem>,
        forceSyncWrite: Boolean = false
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val movedCount = mutateDatabase(
                databaseId = databaseId,
                forceSyncWrite = forceSyncWrite
            ) { loaded ->
                val moveResult = applyEntryStructureChanges(
                    loaded = loaded,
                    targets = items,
                    targetType = KeePassChangeTarget.SECURE_ITEM,
                    operation = KeePassChangeOperation.MOVE_TO_RECYCLE_BIN,
                    matcher = { entry, target, resolutionContext ->
                        matchesSecureItemEntry(entry, target, resolutionContext)
                    }
                )
                MutationPlan(
                    updatedDatabase = moveResult.database,
                    result = moveResult.changedCount,
                    beforeRemoteUpload = { database, workingRevision ->
                        enqueuePendingChangeSetsIfRemote(database, moveResult.changeSets, workingRevision)
                    },
                    afterWrite = { database, writtenDatabase ->
                        dao.updateEntryCount(database.id, countEntries(writtenDatabase.content.group))
                    }
                )
            }
            Result.success(movedCount)
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    suspend fun restoreSecureItemsFromRecycleBin(
        databaseId: Long,
        items: List<SecureItem>,
        forceSyncWrite: Boolean = false
    ): Result<Map<Long, KeePassRestoreTarget>> = withContext(Dispatchers.IO) {
        try {
            val restoredTargets = mutateDatabase(
                databaseId = databaseId,
                forceSyncWrite = forceSyncWrite
            ) { loaded ->
                val restoreResult = restoreEntriesFromRecycleBin(
                    loaded = loaded,
                    targets = items,
                    targetType = KeePassChangeTarget.SECURE_ITEM,
                    matcher = { entry, target, resolutionContext ->
                        matchesSecureItemEntry(entry, target, resolutionContext)
                    },
                    roomId = { it.id },
                    preferredGroupPath = { it.keepassGroupPath },
                    preferredGroupUuid = { it.keepassGroupUuid }
                )
                MutationPlan(
                    updatedDatabase = restoreResult.database,
                    result = restoreResult.targetsByRoomId,
                    beforeRemoteUpload = { database, workingRevision ->
                        enqueuePendingChangeSetsIfRemote(database, restoreResult.changeSets, workingRevision)
                    },
                    afterWrite = { database, writtenDatabase ->
                        dao.updateEntryCount(database.id, countEntries(writtenDatabase.content.group))
                    }
                )
            }
            Result.success(restoredTargets)
        } catch (e: Exception) {
            Result.failure(normalizeError(e))
        }
    }

    internal fun buildEntry(
        entry: PasswordEntry,
        plainPassword: String,
        customFields: List<KeePassCustomFieldData> = emptyList()
    ): Entry {
        val tags = customFields.passwordTagField()
        val created = passwordEntryWriter.buildEntry(entry, plainPassword, customFields.filterNot { it === tags })
        return tags?.let { created.copy(tags = requireNotNull(PasswordTags.decode(it.value))) } ?: created
    }

    private fun List<KeePassCustomFieldData>.passwordTagField() = singleOrNull {
        it.title == PasswordTags.FIELD && PasswordTags.decode(it.value) != null
    }

    internal fun buildPasskeyEntry(passkey: PasskeyEntry): Entry =
        passkeyEntryWriter.buildPasskeyEntry(passkey)

    internal fun buildSecureItemEntry(item: SecureItem): Entry =
        secureItemFieldCodec.buildSecureItemEntry(item)

    private suspend fun buildSecureItemPhotoUpdates(
        item: SecureItem
    ): Map<
        KeePassSecureItemPhotoAttachments.Slot,
        KeePassSecureItemPhotoAttachments.SlotUpdate
    > {
        if (item.itemType != ItemType.BANK_CARD && item.itemType != ItemType.DOCUMENT) {
            return emptyMap()
        }
        val paths = decodeSecureItemImagePaths(item.imagePaths)
            ?: return KeePassSecureItemPhotoAttachments.Slot.entries.associateWith {
                KeePassSecureItemPhotoAttachments.SlotUpdate.Preserve
            }

        return KeePassSecureItemPhotoAttachments.Slot.entries.associateWith { slot ->
            val index = when (slot) {
                KeePassSecureItemPhotoAttachments.Slot.FRONT -> 0
                KeePassSecureItemPhotoAttachments.Slot.BACK -> 1
            }
            val localFileName = paths.getOrNull(index).orEmpty()
            if (localFileName.isBlank()) {
                KeePassSecureItemPhotoAttachments.SlotUpdate.Remove
            } else {
                val bytes = imageManager.readImageBytes(localFileName)
                if (bytes != null) {
                    KeePassSecureItemPhotoAttachments.SlotUpdate.Replace(bytes)
                } else {
                    Log.w(
                        TAG,
                        "Secure item photo cache unavailable; preserving existing KDBX binary " +
                            "itemId=${item.id} type=${item.itemType} slot=$slot"
                    )
                    KeePassSecureItemPhotoAttachments.SlotUpdate.Preserve
                }
            }
        }
    }

    private fun decodeSecureItemImagePaths(raw: String): List<String>? {
        if (raw.isBlank()) return listOf("", "")
        return runCatching { Json.decodeFromString<List<String>>(raw) }.getOrNull()
    }

    private suspend fun hydrateSecureItemImagePaths(
        itemType: ItemType,
        entry: Entry,
        keePassDatabase: KeePassDatabase,
        legacyImagePaths: String
    ): String {
        if (itemType != ItemType.BANK_CARD && itemType != ItemType.DOCUMENT) {
            return legacyImagePaths
        }
        val managedPhotos = KeePassSecureItemPhotoAttachments.readManagedPhotos(
            database = keePassDatabase,
            entry = entry,
            itemType = itemType
        )
        if (managedPhotos.isEmpty()) return legacyImagePaths

        val legacyPaths = decodeSecureItemImagePaths(legacyImagePaths).orEmpty()
        val resolvedPaths = KeePassSecureItemPhotoAttachments.Slot.entries.map { slot ->
            val index = when (slot) {
                KeePassSecureItemPhotoAttachments.Slot.FRONT -> 0
                KeePassSecureItemPhotoAttachments.Slot.BACK -> 1
            }
            val legacyPath = legacyPaths.getOrNull(index).orEmpty()
            val managedPhoto = managedPhotos[slot]
            if (managedPhoto == null) {
                ""
            } else {
                imageManager.saveImageBytes(
                    bytes = managedPhoto.bytes,
                    stableId = managedPhoto.hashHex
                ) ?: legacyPath
            }
        }
        return Json.encodeToString(resolvedPaths)
    }

    private fun buildSecureItemPhotoChangeSets(
        databaseId: Long,
        entryUuid: UUID,
        baseFingerprint: String,
        changes: List<KeePassSecureItemPhotoAttachments.Change>
    ): List<KeePassChangeSet> {
        return changes.map { change ->
            val contentBase64 = if (change.operation == KeePassChangeOperation.ADD_ATTACHMENT) {
                Base64.encodeToString(requireNotNull(change.bytes), Base64.NO_WRAP)
            } else {
                null
            }
            KeePassChangeSet(
                databaseId = databaseId,
                target = KeePassChangeTarget.SECURE_ITEM,
                operation = change.operation,
                entryUuid = entryUuid.toString(),
                baseFingerprint = baseFingerprint,
                attachmentPatch = KeePassAttachmentChangePatch(
                    fileName = change.fileName,
                    binaryHash = change.binaryHash,
                    protected = change.protected,
                    compressed = change.compressed,
                    contentBase64 = contentBase64
                )
            )
        }
    }

    internal fun portableSecureItemFields(item: SecureItem): Map<String, String> =
        secureItemFieldCodec.portableSecureItemFields(item)

    private fun portableSecureItemDataForKeePass(item: SecureItem): String {
        val itemData = item.itemData
        if (itemData.isBlank() || !securityManager.looksLikeMonicaCiphertext(itemData)) {
            return itemData
        }
        return runCatching { securityManager.decryptData(itemData) }.getOrElse { error ->
            throw IllegalStateException(
                "Cannot write encrypted secure item data to KeePass for itemId=${item.id}",
                error
            )
        }
    }

    private fun updateEntry(
        keePassDatabase: KeePassDatabase,
        databaseId: Long?,
        entry: PasswordEntry,
        plainPassword: String,
        customFields: List<KeePassCustomFieldData> = emptyList()
    ): KeePassEntryUpdateResult {
        val resolutionContext = buildResolutionContext(keePassDatabase)
        val (entryContexts, _) = collectEntryContexts(keePassDatabase)
        val matchedContext = entryContexts.firstOrNull { context ->
            matchesPasswordEntry(context.entry, entry, resolutionContext)
        }
        if (matchedContext == null) {
            return KeePassEntryUpdateResult(
                database = keePassDatabase,
                changed = false,
                changeSets = emptyList()
            )
        }

        val tags = customFields.passwordTagField()
        val fieldPatch = passwordEntryWriter.buildPasswordEntryFieldPatch(
            entry, plainPassword, customFields.filterNot { it === tags }, matchedContext.entry)
        val resolvedDatabaseId = requireNotNull(databaseId) {
            "Foreground KeePass password update requires a database id"
        }
        val changeSets = buildFieldUpdateChangeSets(
            database = keePassDatabase,
            databaseId = resolvedDatabaseId,
            target = KeePassChangeTarget.PASSWORD,
            matchedContext = matchedContext,
            targetGroupPath = entry.keepassGroupPath,
            fieldPatch = fieldPatch.toChangePatch(
                managedScope = KeePassManagedFieldScope.PASSWORD,
                baseEntry = matchedContext.entry
            ),
            includeMoveChange = true,
            tags = tags?.let { PasswordTags.decode(it.value) }?.takeUnless { it == matchedContext.entry.tags },
        )
        val updatedDatabase = KeePassChangeSetApplier().applyAll(
            database = keePassDatabase,
            changes = changeSets
        ).updatedDatabase
        return KeePassEntryUpdateResult(
            database = updatedDatabase,
            changed = true,
            changeSets = changeSets
        )
    }

    private fun updateSecureItemInternal(
        keePassDatabase: KeePassDatabase,
        databaseId: Long?,
        item: SecureItem,
        photoUpdates: Map<
            KeePassSecureItemPhotoAttachments.Slot,
            KeePassSecureItemPhotoAttachments.SlotUpdate
        > = emptyMap()
    ): KeePassEntryUpdateResult {
        val resolutionContext = buildResolutionContext(keePassDatabase)
        val (entryContexts, _) = collectEntryContexts(keePassDatabase)
        val matchedContext = entryContexts.firstOrNull { context ->
            matchesSecureItemEntry(context.entry, item, resolutionContext)
        } ?: return KeePassEntryUpdateResult(
            database = keePassDatabase,
            changed = false,
            changeSets = emptyList()
        )
        val resolvedDatabaseId = requireNotNull(databaseId) {
            "Foreground KeePass secure-item update requires a database id"
        }
        val fieldPatch = secureItemFieldCodec.buildSecureItemEntryFieldPatch(item, matchedContext.entry, resolutionContext)
        val matchedEntry = matchedContext.entry
        val photoPreview = KeePassSecureItemPhotoAttachments.synchronize(
            database = keePassDatabase,
            entryUuid = matchedEntry.uuid,
            itemType = item.itemType,
            updates = photoUpdates
        )
        val fieldChangeSets = buildFieldUpdateChangeSets(
            database = keePassDatabase,
            databaseId = resolvedDatabaseId,
            target = KeePassChangeTarget.SECURE_ITEM,
            matchedContext = matchedContext,
            targetGroupPath = item.keepassGroupPath,
            fieldPatch = fieldPatch.toChangePatch(
                managedScope = if (item.itemType == ItemType.TOTP) KeePassManagedFieldScope.EXPLICIT_ONLY else KeePassManagedFieldScope.SECURE_ITEM,
                baseEntry = matchedContext.entry
            ),
            includeMoveChange = true
        )
        val photoChangeSets = buildSecureItemPhotoChangeSets(
            databaseId = resolvedDatabaseId,
            entryUuid = matchedEntry.uuid,
            baseFingerprint = buildConflictEntrySignature(matchedEntry),
            changes = photoPreview.changes
        )
        val changeSets = fieldChangeSets + photoChangeSets
        val updatedDatabase = KeePassChangeSetApplier().applyAll(
            database = keePassDatabase,
            changes = changeSets
        ).updatedDatabase
        return KeePassEntryUpdateResult(
            database = updatedDatabase,
            changed = true,
            changeSets = changeSets
        )
    }

    private fun updatePasskeyInternal(
        keePassDatabase: KeePassDatabase,
        databaseId: Long?,
        passkey: PasskeyEntry
    ): KeePassEntryUpdateResult {
        val resolutionContext = buildResolutionContext(keePassDatabase)
        val (entryContexts, _) = collectEntryContexts(keePassDatabase)
        val matchedContext = entryContexts.firstOrNull { context ->
            matchesPasskeyEntry(context.entry, passkey, resolutionContext)
        }
        if (matchedContext == null) {
            return KeePassEntryUpdateResult(
                database = keePassDatabase,
                changed = false,
                changeSets = emptyList()
            )
        }
        val existingEntry = matchedContext.entry
        val fieldPatch = passkeyEntryWriter.buildPasskeyEntryFieldPatch(passkey, existingEntry)
        val resolvedDatabaseId = requireNotNull(databaseId) {
            "Foreground KeePass passkey update requires a database id"
        }
        val changeSets = buildFieldUpdateChangeSets(
            database = keePassDatabase,
            databaseId = resolvedDatabaseId,
            target = KeePassChangeTarget.PASSKEY,
            matchedContext = matchedContext,
            targetGroupPath = passkey.keepassGroupPath,
            fieldPatch = fieldPatch.toChangePatch(
                managedScope = KeePassManagedFieldScope.PASSKEY,
                baseEntry = matchedContext.entry
            ),
            includeMoveChange = true
        )
        val updatedDatabase = KeePassChangeSetApplier().applyAll(
            database = keePassDatabase,
            changes = changeSets
        ).updatedDatabase
        return KeePassEntryUpdateResult(
            database = updatedDatabase,
            changed = true,
            changeSets = changeSets
        )
    }

    private fun buildFieldUpdateChangeSets(
        database: KeePassDatabase,
        databaseId: Long?,
        target: KeePassChangeTarget,
        matchedContext: EntryTraversalContext?,
        targetGroupPath: String?,
        fieldPatch: KeePassFieldChangePatch,
        includeMoveChange: Boolean,
        tags: List<String>? = null,
    ): List<KeePassChangeSet> {
        if (databaseId == null || databaseId <= 0 || matchedContext == null) {
            return emptyList()
        }
        val baseFingerprint = buildConflictEntrySignature(matchedContext.entry)
        val entryUuid = matchedContext.entry.uuid.toString()
        val sourceGroupUuid = matchedContext.groupUuid?.toString()
        val changes = mutableListOf(
            KeePassChangeSet(
                databaseId = databaseId,
                target = target,
                operation = if (tags == null) KeePassChangeOperation.FIELD_PATCH else KeePassChangeOperation.ENTRY_EDIT_PATCH,
                entryPresentationPatch = tags?.let {
                    KeePassEntryPresentationPatch(tags = it,
                        basePropertiesSignature = KeePassEntryFingerprint.buildProperties(matchedContext.entry))
                },
                entryUuid = entryUuid,
                baseFingerprint = baseFingerprint,
                baseGroupPath = matchedContext.groupPath,
                baseGroupUuid = sourceGroupUuid,
                fieldPatch = fieldPatch
            )
        )
        if (includeMoveChange && matchedContext.groupUuid != null) {
            val targetPath = targetGroupPath?.takeIf { it.isNotBlank() }
            val targetGroupUuid = if (targetPath == null) {
                database.content.group.uuid
            } else {
                findGroupUuidByPath(
                    group = database.content.group,
                    currentPathKey = null,
                    targetPathKey = targetPath
                )
            }
            if (targetGroupUuid != null && targetGroupUuid != matchedContext.groupUuid) {
                changes += KeePassChangeSet(
                    databaseId = databaseId,
                    target = target,
                    operation = KeePassChangeOperation.MOVE_ENTRY,
                    entryUuid = entryUuid,
                    baseFingerprint = baseFingerprint,
                    baseGroupPath = matchedContext.groupPath,
                    baseGroupUuid = sourceGroupUuid,
                    structurePatch = KeePassStructureChangePatch(
                        sourceGroupPath = matchedContext.groupPath,
                        sourceGroupUuid = sourceGroupUuid,
                        targetGroupPath = targetPath,
                        targetGroupUuid = targetGroupUuid.toString()
                    )
                )
            }
        }
        return changes
    }

    private fun removeEntry(
        keePassDatabase: KeePassDatabase,
        entry: PasswordEntry
    ): Pair<KeePassDatabase, Int> {
        val resolutionContext = buildResolutionContext(keePassDatabase)
        val matcher: (Entry) -> Boolean = { existing ->
            matchesPasswordEntry(existing, entry, resolutionContext)
        }
        val result = treeEditor.removeEntryInGroup(keePassDatabase.content.group, matcher)
        val updatedDatabase = if (result.second > 0) {
            keePassDatabase.modifyParentGroup { result.first }
        } else {
            keePassDatabase
        }
        return updatedDatabase to result.second
    }

    private fun removeSecureItem(
        keePassDatabase: KeePassDatabase,
        item: SecureItem
    ): Pair<KeePassDatabase, Int> {
        val resolutionContext = buildResolutionContext(keePassDatabase)
        val matcher: (Entry) -> Boolean = { existing ->
            matchesSecureItemEntry(existing, item, resolutionContext)
        }
        val result = treeEditor.removeEntryInGroup(keePassDatabase.content.group, matcher)
        val updatedDatabase = if (result.second > 0) {
            keePassDatabase.modifyParentGroup { result.first }
        } else {
            keePassDatabase
        }
        return updatedDatabase to result.second
    }

    private fun updateEntryInGroup(
        group: Group,
        matcher: (Entry) -> Boolean,
        updater: (Entry) -> Entry
    ): Pair<Group, Boolean> {
        var updated = false
        val newEntries = group.entries.map { entry ->
            if (!updated && matcher(entry)) {
                updated = true
                updater(entry)
            } else {
                entry
            }
        }
        val newGroups = group.groups.map { sub ->
            val result = updateEntryInGroup(sub, matcher, updater)
            if (result.second) {
                updated = true
            }
            result.first
        }
        return group.copy(entries = newEntries, groups = newGroups) to updated
    }

    private fun removeAndCollectEntriesInGroup(
        group: Group,
        matcher: (Entry) -> Boolean,
        inRecycleBin: Boolean,
        recycleBinUuid: UUID?,
        removedEntries: MutableList<RemovedEntryContext>
    ): Pair<Group, Int> {
        val currentInRecycle = inRecycleBin || (recycleBinUuid != null && group.uuid == recycleBinUuid)
        var removedCount = 0

        val keptEntries = mutableListOf<Entry>()
        group.entries.forEach { entry ->
            val shouldRemove = matcher(entry) && !currentInRecycle
            if (shouldRemove) {
                removedEntries += RemovedEntryContext(
                    entry = entry,
                    previousParentUuid = group.uuid
                )
                removedCount++
            } else {
                keptEntries += entry
            }
        }

        val newGroups = group.groups.map { sub ->
            val result = removeAndCollectEntriesInGroup(
                group = sub,
                matcher = matcher,
                inRecycleBin = currentInRecycle,
                recycleBinUuid = recycleBinUuid,
                removedEntries = removedEntries
            )
            removedCount += result.second
            result.first
        }

        return group.copy(entries = keptEntries, groups = newGroups) to removedCount
    }

    private data class KeePassRecycleRestoreResult(
        val database: KeePassDatabase,
        val targetsByRoomId: Map<Long, KeePassRestoreTarget>,
        val changeSets: List<KeePassChangeSet>
    )

    private data class KeePassStructureApplyResult(
        val database: KeePassDatabase,
        val changedCount: Int,
        val changeSets: List<KeePassChangeSet>
    )

    private data class KeePassEntryUpdateResult(
        val database: KeePassDatabase,
        val changed: Boolean,
        val changeSets: List<KeePassChangeSet>
    )

    private fun <T> applyEntryStructureChanges(
        loaded: LoadedDatabase,
        targets: List<T>,
        targetType: KeePassChangeTarget,
        operation: KeePassChangeOperation,
        matcher: (Entry, T, KeePassEntryResolutionContext) -> Boolean
    ): KeePassStructureApplyResult {
        require(
            operation == KeePassChangeOperation.MOVE_TO_RECYCLE_BIN ||
                operation == KeePassChangeOperation.PERMANENT_DELETE
        ) {
            "Unsupported KeePass structure operation for entry apply: $operation"
        }
        if (targets.isEmpty()) {
            return KeePassStructureApplyResult(
                database = loaded.keePassDatabase,
                changedCount = 0,
                changeSets = emptyList()
            )
        }

        val preparedDatabase = if (operation == KeePassChangeOperation.MOVE_TO_RECYCLE_BIN) {
            KeePassRecycleBinPolicy().ensure(loaded.keePassDatabase).database
        } else {
            loaded.keePassDatabase
        }
        val recycleBinUuid = if (operation == KeePassChangeOperation.MOVE_TO_RECYCLE_BIN) {
            resolveRecycleBinUuid(preparedDatabase.content.meta)
                ?: throw IllegalStateException("KeePass recycle bin unavailable after repair")
        } else {
            resolveRecycleBinUuid(preparedDatabase.content.meta)
        }
        val recycleBinPath = recycleBinUuid?.let {
            findGroupPathByUuid(
                group = preparedDatabase.content.group,
                currentPathKey = null,
                targetUuid = it
            )
        }
        if (operation == KeePassChangeOperation.MOVE_TO_RECYCLE_BIN && recycleBinPath == null) {
            throw IllegalStateException("KeePass recycle bin path unavailable")
        }

        val (entryContexts, hasRecycleBinMeta) = collectEntryContexts(preparedDatabase)
        val resolutionContext = KeePassFieldReferenceResolver.buildContext(entryContexts.map { it.entry })
        val applier = KeePassChangeSetApplier()
        var currentDatabase = preparedDatabase
        var changedCount = 0
        val appliedChangeSets = mutableListOf<KeePassChangeSet>()
        val usedEntryUuids = mutableSetOf<UUID>()

        targets.forEach { target ->
            val context = entryContexts.firstOrNull { candidate ->
                candidate.entry.uuid !in usedEntryUuids &&
                    candidate.matchesStructureOperationScope(
                        operation = operation,
                        hasRecycleBinMeta = hasRecycleBinMeta
                    ) &&
                    matcher(candidate.entry, target, resolutionContext)
            } ?: return@forEach
            val parentUuid = context.groupUuid
                ?: throw IllegalStateException("KeePass entry parent group unavailable for ${context.entry.uuid}")

            val structurePatch = when (operation) {
                KeePassChangeOperation.MOVE_TO_RECYCLE_BIN -> KeePassStructureChangePatch(
                    sourceGroupPath = context.groupPath,
                    sourceGroupUuid = parentUuid.toString(),
                    targetGroupPath = recycleBinPath,
                    targetGroupUuid = recycleBinUuid!!.toString(),
                    recycleBinGroupUuid = recycleBinUuid.toString(),
                    previousParentGroupUuid = parentUuid.toString()
                )
                KeePassChangeOperation.PERMANENT_DELETE -> KeePassStructureChangePatch(
                    sourceGroupPath = context.groupPath,
                    sourceGroupUuid = parentUuid.toString(),
                    recycleBinGroupUuid = recycleBinUuid?.toString(),
                    previousParentGroupUuid = context.entry.previousParentGroup?.toString()
                )
                else -> error("Unsupported KeePass structure operation: $operation")
            }

            val changeSet = KeePassChangeSet(
                databaseId = loaded.database.id,
                target = targetType,
                operation = operation,
                entryUuid = context.entry.uuid.toString(),
                baseFingerprint = buildConflictEntrySignature(context.entry),
                baseGroupPath = context.groupPath,
                baseGroupUuid = parentUuid.toString(),
                structurePatch = structurePatch
            )

            currentDatabase = applier.apply(currentDatabase, changeSet).updatedDatabase
            usedEntryUuids += context.entry.uuid
            appliedChangeSets += changeSet
            changedCount++
        }

        return KeePassStructureApplyResult(
            database = currentDatabase,
            changedCount = changedCount,
            changeSets = appliedChangeSets
        )
    }

    private fun EntryTraversalContext.matchesStructureOperationScope(
        operation: KeePassChangeOperation,
        hasRecycleBinMeta: Boolean
    ): Boolean {
        return when (operation) {
            KeePassChangeOperation.MOVE_TO_RECYCLE_BIN -> !isInKeePassRecycleBin(hasRecycleBinMeta)
            KeePassChangeOperation.PERMANENT_DELETE -> true
            else -> false
        }
    }

    private fun <T> restoreEntriesFromRecycleBin(
        loaded: LoadedDatabase,
        targets: List<T>,
        targetType: KeePassChangeTarget,
        matcher: (Entry, T, KeePassEntryResolutionContext) -> Boolean,
        roomId: (T) -> Long,
        preferredGroupPath: (T) -> String?,
        preferredGroupUuid: (T) -> String?
    ): KeePassRecycleRestoreResult {
        if (targets.isEmpty()) {
            return KeePassRecycleRestoreResult(
                database = loaded.keePassDatabase,
                targetsByRoomId = emptyMap(),
                changeSets = emptyList()
            )
        }

        val recycleBinUuid = resolveRecycleBinUuid(loaded.keePassDatabase.content.meta)
            ?: throw IllegalStateException("KeePass recycle bin unavailable")
        val (entryContexts, hasRecycleBinMeta) = collectEntryContexts(loaded.keePassDatabase)
        val resolutionContext = KeePassFieldReferenceResolver.buildContext(entryContexts.map { it.entry })
        val groupContextIndex = buildGroupTraversalContextIndex(loaded.keePassDatabase)
        val applier = KeePassChangeSetApplier()
        var currentDatabase = loaded.keePassDatabase
        val restoredTargets = linkedMapOf<Long, KeePassRestoreTarget>()
        val appliedChangeSets = mutableListOf<KeePassChangeSet>()
        val usedEntryUuids = mutableSetOf<UUID>()

        targets.forEach { target ->
            val targetRoomId = roomId(target)
            val context = entryContexts.firstOrNull { candidate ->
                candidate.entry.uuid !in usedEntryUuids &&
                    candidate.isInKeePassRecycleBin(hasRecycleBinMeta) &&
                    matcher(candidate.entry, target, resolutionContext)
            } ?: return@forEach

            val restoreTarget = resolveRestoreTargetFromEntryContext(
                entryContext = context,
                hasRecycleBinMeta = hasRecycleBinMeta,
                groupContextIndex = groupContextIndex
            ).withFallback(
                preferredGroupPath = preferredGroupPath(target),
                preferredGroupUuid = preferredGroupUuid(target),
                groupContextIndex = groupContextIndex
            )
            val previousParentUuid = context.entry.previousParentGroup
                ?: parseUuid(restoreTarget.groupUuid)
                ?: throw IllegalStateException("KeePass recycle bin restore target unavailable for ${context.entry.uuid}")

            val changeSet = KeePassChangeSet(
                databaseId = loaded.database.id,
                target = targetType,
                operation = KeePassChangeOperation.RESTORE_FROM_RECYCLE_BIN,
                entryUuid = context.entry.uuid.toString(),
                baseFingerprint = buildConflictEntrySignature(context.entry),
                baseGroupPath = context.groupPath,
                baseGroupUuid = context.groupUuid?.toString(),
                structurePatch = KeePassStructureChangePatch(
                    sourceGroupPath = context.groupPath,
                    sourceGroupUuid = context.groupUuid?.toString(),
                    targetGroupPath = restoreTarget.groupPath,
                    targetGroupUuid = restoreTarget.groupUuid ?: previousParentUuid.toString(),
                    recycleBinGroupUuid = recycleBinUuid.toString(),
                    previousParentGroupUuid = previousParentUuid.toString()
                )
            )

            currentDatabase = applier.apply(currentDatabase, changeSet).updatedDatabase
            usedEntryUuids += context.entry.uuid
            appliedChangeSets += changeSet
            restoredTargets[targetRoomId] = restoreTarget.copy(
                groupUuid = restoreTarget.groupUuid ?: previousParentUuid.toString()
            )
        }

        return KeePassRecycleRestoreResult(
            database = currentDatabase,
            targetsByRoomId = restoredTargets,
            changeSets = appliedChangeSets
        )
    }

    private fun EntryTraversalContext.isInKeePassRecycleBin(hasRecycleBinMeta: Boolean): Boolean {
        return isInRecycleBinByMeta
    }

    private fun KeePassRestoreTarget.withFallback(
        preferredGroupPath: String?,
        preferredGroupUuid: String?,
        groupContextIndex: Map<UUID, GroupTraversalContext>
    ): KeePassRestoreTarget {
        if (!groupUuid.isNullOrBlank() || !groupPath.isNullOrBlank()) {
            return this
        }
        val preferredUuid = parseUuid(preferredGroupUuid)
        if (preferredUuid != null) {
            val preferredContext = groupContextIndex[preferredUuid]
            if (preferredContext != null && !preferredContext.isInRecycleBinByMeta) {
                return KeePassRestoreTarget(
                    groupPath = preferredContext.pathKey,
                    groupUuid = preferredContext.groupUuid.toString()
                )
            }
        }
        if (!preferredGroupPath.isNullOrBlank() && groupContextIndex.values.none {
                it.pathKey == preferredGroupPath && it.isInRecycleBinByMeta
            }) {
            return KeePassRestoreTarget(
                groupPath = preferredGroupPath,
                groupUuid = preferredGroupUuid
            )
        }
        return this
    }

    private fun matchByKey(
        entry: Entry,
        target: PasswordEntry,
        resolutionContext: KeePassEntryResolutionContext? = null
    ): Boolean {
        val title = getStandardTitle(entry, resolutionContext)
        val username = getStandardUsername(entry, resolutionContext)
        val url = getStandardUrl(entry, resolutionContext)
        return title.equals(target.title, true) &&
            username.equals(target.username, true) &&
            url.equals(target.website, true)
    }

    private fun matchesPasswordEntry(
        entry: Entry,
        target: PasswordEntry,
        resolutionContext: KeePassEntryResolutionContext? = null
    ): Boolean {
        val targetUuid = parseUuid(target.keepassEntryUuid)
        if (targetUuid != null) return entry.uuid == targetUuid
        val monicaId = getFieldValue(entry, FIELD_MONICA_LOCAL_ID, resolutionContext).toLongOrNull()
        if (monicaId != null && target.id > 0 && monicaId == target.id) {
            return true
        }
        return matchByKey(entry, target, resolutionContext)
    }

    private fun matchSecureItemByKey(
        entry: Entry,
        target: SecureItem,
        resolutionContext: KeePassEntryResolutionContext? = null
    ): Boolean {
        val title = getFieldValue(entry, "Title", resolutionContext)
        val itemType = getFieldValue(entry, FIELD_MONICA_ITEM_TYPE, resolutionContext)
        return title.equals(target.title, true) &&
            itemType.equals(target.itemType.name, true)
    }

    private fun matchesSecureItemEntry(
        entry: Entry,
        target: SecureItem,
        resolutionContext: KeePassEntryResolutionContext? = null
    ): Boolean {
        val targetUuid = parseUuid(target.keepassEntryUuid)
        if (targetUuid != null) return entry.uuid == targetUuid
        val monicaId = getFieldValue(entry, FIELD_MONICA_ITEM_ID, resolutionContext).toLongOrNull()
        if (monicaId != null && target.id > 0 && monicaId == target.id) {
            return true
        }
        return matchSecureItemByKey(entry, target, resolutionContext)
    }

    private fun matchesPasskeyEntry(
        entry: Entry,
        target: PasskeyEntry,
        resolutionContext: KeePassEntryResolutionContext? = null
    ): Boolean {
        val targetCredentialId = PasskeyCredentialIdCodec.normalize(target.credentialId) ?: target.credentialId
        val credentialId = getFieldValue(entry, FIELD_MONICA_PASSKEY_CREDENTIAL_ID, resolutionContext)
        if (credentialId.isNotBlank()) {
            val normalized = PasskeyCredentialIdCodec.normalize(credentialId) ?: credentialId
            if (normalized == targetCredentialId) {
                return true
            }
        }

        val keepassDxCredentialId = getFieldValue(entry, KeePassDxPasskeyCodec.FIELD_CREDENTIAL_ID, resolutionContext)
        if (keepassDxCredentialId.isNotBlank()) {
            val normalized = PasskeyCredentialIdCodec.normalize(keepassDxCredentialId) ?: keepassDxCredentialId
            if (normalized == targetCredentialId) {
                return true
            }
        }

        val payload = getFieldValue(entry, FIELD_MONICA_PASSKEY_DATA, resolutionContext)
        val decoded = KeePassPasskeySyncCodec.decode(
            raw = payload,
            databaseId = target.keepassDatabaseId ?: -1L,
            groupPath = target.keepassGroupPath,
            groupUuid = null
        )
        val decodedCredentialId = PasskeyCredentialIdCodec.normalize(decoded?.credentialId) ?: decoded?.credentialId
        return decodedCredentialId == targetCredentialId
    }

    private fun analyzePasswordEntry(
        entry: Entry,
        groupPath: String?,
        groupUuid: UUID?,
        isInRecycleBinByMeta: Boolean,
        hasRecycleBinMeta: Boolean,
        resolutionContext: KeePassEntryResolutionContext? = null,
        countOnly: Boolean = false,
    ): KeePassPasswordEntryAnalysis {
        fun result(
            data: KeePassEntryData? = null,
            skipReason: KeePassPasswordSkipReason? = null,
            hasPasskeyFields: Boolean,
            title: String,
            username: String,
            password: String,
            url: String,
            notes: String
        ) = KeePassPasswordEntryAnalysis(
            data = data,
            skipReason = skipReason,
            hasPasskeyFields = hasPasskeyFields,
            hasTitle = title.isNotBlank(),
            hasUsername = username.isNotBlank(),
            hasPassword = password.isNotBlank(),
            hasUrl = url.isNotBlank(),
            hasNotes = notes.isNotBlank(),
            fieldNames = if (skipReason == null) emptyList() else entry.fields.keys.sorted()
        )

        val title = getStandardTitle(entry, resolutionContext)
        val username = getStandardUsername(entry, resolutionContext)
        val password = resolveEntryPassword(entry, resolutionContext)
        val url = getStandardUrl(entry, resolutionContext)
        val notes = getStandardNotes(entry, resolutionContext)
        val hasPasskeyFields = isPasskeyEntry(entry, resolutionContext)

        // Only hide an entry when its specialized projection can actually be read.
        if (resolveMonicaSecureItemPayload(entry, resolutionContext) != null) {
            return result(
                skipReason = KeePassPasswordSkipReason.MONICA_SECURE_ITEM,
                hasPasskeyFields = hasPasskeyFields,
                title = title,
                username = username,
                password = password,
                url = url,
                notes = notes
            )
        }
        if (
            hasPasskeyFields &&
            entryToPasskey(entry, -1L, groupPath, groupUuid, resolutionContext) != null &&
            username.isBlank() &&
            password.isBlank() &&
            url.isBlank() &&
            notes.isBlank()
        ) {
            return result(
                skipReason = KeePassPasswordSkipReason.PURE_PASSKEY,
                hasPasskeyFields = hasPasskeyFields,
                title = title,
                username = username,
                password = password,
                url = url,
                notes = notes
            )
        }
        if (isEnhancedEntryTemplate(entry, title, username, password, url, notes, resolutionContext)) {
            Log.d(TAG, "Skip KeePassXC template entry from password sync")
            return result(
                skipReason = KeePassPasswordSkipReason.TEMPLATE,
                hasPasskeyFields = hasPasskeyFields,
                title = title,
                username = username,
                password = password,
                url = url,
                notes = notes
            )
        }
        // All exclusion rules above also apply to registration counts. Only a reader needs
        // the remaining fields, custom payloads and presentation of an accepted entry.
        if (countOnly) return result(hasPasskeyFields = hasPasskeyFields, title = title,
            username = username, password = password, url = url, notes = notes)
        val sshKeyData = SshKeyDataCodec.encode(
            SshKeyData(
                algorithm = getFieldValue(entry, FIELD_MONICA_SSH_ALGORITHM, resolutionContext),
                keySize = getFieldValue(entry, FIELD_MONICA_SSH_KEY_SIZE, resolutionContext).toIntOrNull() ?: 0,
                publicKeyOpenSsh = getFieldValue(entry, FIELD_MONICA_SSH_PUBLIC_KEY, resolutionContext),
                privateKeyOpenSsh = getFieldValue(entry, FIELD_MONICA_SSH_PRIVATE_KEY, resolutionContext),
                fingerprintSha256 = getFieldValue(entry, FIELD_MONICA_SSH_FINGERPRINT, resolutionContext),
                comment = getFieldValue(entry, FIELD_MONICA_SSH_COMMENT, resolutionContext),
                format = getFieldValue(entry, FIELD_MONICA_SSH_FORMAT, resolutionContext)
                    .ifBlank { SshKeyData.FORMAT_OPENSSH }
            )
        )
        // Empty standard fields are valid: custom strings, binaries and history still belong to this UUID.
        val monicaId = getFieldValue(entry, FIELD_MONICA_LOCAL_ID, resolutionContext).toLongOrNull()
        val inRecycleBin = resolveRecycleBinFlag(
            groupPath = groupPath,
            isInRecycleBinByMeta = isInRecycleBinByMeta,
            hasRecycleBinMeta = hasRecycleBinMeta
        )
        // WIFI 识别：优先使用 Monica 自己写的元数据（包含安全类型/代理/IP 等），
        // 兜底看 keepass2android WLan 模板的 SSID 字段；两者都有的话 Monica 元
        // 数据更完整，优先用它。
        val monicaLoginType = getFieldValue(entry, FIELD_MONICA_LOGIN_TYPE, resolutionContext)
        val monicaWifiJson = getFieldValue(entry, FIELD_MONICA_WIFI_DATA, resolutionContext)
        val ssidField = getFieldValue(entry, FIELD_WIFI_SSID, resolutionContext)
        val appPackageName = getFieldValueIgnoreCase(
            entry,
            resolutionContext,
            FIELD_APP_PACKAGE_NAME,
            "AppPackageName",
            "MonicaAppPackageName",
            "AndroidAppPackageName",
            "PackageName"
        )
        val appName = getFieldValueIgnoreCase(
            entry,
            resolutionContext,
            FIELD_APP_NAME,
            "AppName",
            "MonicaAppName",
            "Application",
            "Application Name"
        )
        val email = getFieldValueIgnoreCase(entry, resolutionContext, FIELD_EMAIL, "E-mail", "Mail")
        val phone = getFieldValueIgnoreCase(entry, resolutionContext, FIELD_PHONE, "Phone Number", "Telephone")
        val addressLine = getFieldValueIgnoreCase(entry, resolutionContext, FIELD_ADDRESS_LINE, "Address Line")
        val city = getFieldValueIgnoreCase(entry, resolutionContext, FIELD_CITY)
        val state = getFieldValueIgnoreCase(entry, resolutionContext, FIELD_STATE, "Province")
        val zipCode = getFieldValueIgnoreCase(entry, resolutionContext, FIELD_POSTAL_CODE, "PostalCode", "Zip Code", "ZipCode")
        val country = getFieldValueIgnoreCase(entry, resolutionContext, FIELD_COUNTRY)
        val creditCardNumber = getFieldValueIgnoreCase(
            entry,
            resolutionContext,
            FIELD_CARD_NUMBER,
            "CardNumber",
            "Credit Card Number",
            "CreditCardNumber"
        )
        val creditCardHolder = getFieldValueIgnoreCase(
            entry,
            resolutionContext,
            FIELD_CARD_HOLDER,
            "CardHolder",
            "Credit Card Holder",
            "CreditCardHolder"
        )
        val creditCardExpiry = getFieldValueIgnoreCase(
            entry,
            resolutionContext,
            FIELD_CARD_EXPIRY,
            "CardExpiry",
            "Expiration Date",
            "Expiry Date"
        )
        val creditCardCVV = getFieldValueIgnoreCase(entry, resolutionContext, FIELD_CARD_CVV, "CardCVV", "CVV", "CVC")
        val ssoProvider = getFieldValueIgnoreCase(
            entry,
            resolutionContext,
            FIELD_SSO_PROVIDER,
            "SsoProvider",
            "MonicaSsoProvider"
        )
        val ssoRefEntryId = getFieldValueIgnoreCase(
            entry,
            resolutionContext,
            FIELD_MONICA_SSO_REF_ENTRY_ID,
            "SsoRefEntryId",
            "MonicaSsoRefId"
        ).toLongOrNull()
        val customFields = extractKeePassCustomFieldsForPasswordEntry(
            entry.fields.mapNotNull { (key, value) ->
                // Standard fields were resolved above. They cannot be portable wrappers or custom fields.
                if (key in KeePassFieldRegistry.standardFields) return@mapNotNull null
                KeePassRawStringField(
                    key = key,
                    value = getFieldValue(entry, key, resolutionContext),
                    isProtected = value is EntryValue.Encrypted
                )
            },
            preserveOpaqueMetadata = getFieldValue(entry, FIELD_MONICA_ITEM_TYPE, resolutionContext).isNotBlank() || hasPasskeyFields
        )
        val (resolvedLoginType, resolvedWifiJson) = when {
            getFieldValue(entry, "monica_gpg_type", resolutionContext) == "GPG_KEY" -> "GPG_KEY" to ""
            getFieldValue(entry, takagi.ru.monica.data.model.ApiKeyEntryFields.MARKER, resolutionContext) == takagi.ru.monica.data.model.ApiKeyEntryFields.TYPE ->
                takagi.ru.monica.data.model.ApiKeyEntryFields.TYPE to ""
            monicaLoginType.equals("WIFI", ignoreCase = true) && monicaWifiJson.isNotBlank() ->
                "WIFI" to monicaWifiJson
            monicaLoginType.equals("WIFI", ignoreCase = true) -> {
                val wifi = takagi.ru.monica.data.model.WifiData(ssid = ssidField.ifBlank { title })
                "WIFI" to wifi.toJson()
            }
            ssidField.isNotBlank() -> {
                // 外部客户端（kp2a/KeePassXC 手动填 SSID 字段）写入的兼容条目。
                val wifi = takagi.ru.monica.data.model.WifiData(ssid = ssidField)
                "WIFI" to wifi.toJson()
            }
            monicaLoginType.equals("SSO", ignoreCase = true) || ssoProvider.isNotBlank() -> "SSO" to ""
            monicaLoginType.equals("SSH_KEY", ignoreCase = true) -> "SSH_KEY" to ""
            monicaLoginType == "API_TOKEN" || monicaLoginType == takagi.ru.monica.data.model.LOGIN_TYPE_BARCODE -> monicaLoginType to ""
            monicaLoginType == takagi.ru.monica.data.model.LOGIN_TYPE_STEAM_MAFILE ||
                takagi.ru.monica.steam.data.SteamExternalMaFileContract.isMarked(customFields.map { it.title to it.value }) ->
                takagi.ru.monica.data.model.LOGIN_TYPE_STEAM_MAFILE to ""
            else -> "PASSWORD" to ""
        }
        val data = KeePassEntryData(
            title = title,
            username = username,
            password = password,
            url = url,
            notes = notes,
            appPackageName = appPackageName,
            appName = appName,
            email = email,
            phone = phone,
            addressLine = addressLine,
            city = city,
            state = state,
            zipCode = zipCode,
            country = country,
            creditCardNumber = creditCardNumber,
            creditCardHolder = creditCardHolder,
            creditCardExpiry = creditCardExpiry,
            creditCardCVV = creditCardCVV,
            sshKeyData = sshKeyData,
            createdAtMillis = entry.times?.creationTime?.toEpochMilli(),
            updatedAtMillis = entry.times?.lastModificationTime?.toEpochMilli(),
            monicaLocalId = monicaId,
            entryUuid = entry.uuid.toString(),
            groupPath = groupPath,
            groupUuid = groupUuid?.toString(),
            isInRecycleBin = inRecycleBin,
            loginType = resolvedLoginType,
            ssoProvider = ssoProvider,
            ssoRefEntryId = ssoRefEntryId,
            wifiMetadata = resolvedWifiJson,
            customFields = customFields,
            hasPasskeyFields = hasPasskeyFields,
            monicaPresentation = takagi.ru.monica.keepass.KeePassMonicaPasswordStore.UI_FIELDS
                .filter { entry.fields.containsKey(it) }.associateWith { getFieldValue(entry, it, resolutionContext) },
            authenticatorKey = parseStandardTotpFromEntry(entry, resolutionContext)
                ?.let { TotpDataResolver.toStoredPayload(title, it) }.orEmpty()
        )
        return result(
            data = data,
            hasPasskeyFields = hasPasskeyFields,
            title = title,
            username = username,
            password = password,
            url = url,
            notes = notes
        )
    }

    private fun buildPasswordEntrySkipSample(
        context: EntryTraversalContext,
        analysis: KeePassPasswordEntryAnalysis,
        reason: KeePassPasswordSkipReason
    ): String {
        val uuidSuffix = context.entry.uuid.toString().takeLast(8)
        val fields = analysis.fieldNames
            .take(18)
            .joinToString("|")
            .ifBlank { "-" }
        val moreFields = (analysis.fieldNames.size - 18).takeIf { it > 0 }?.let { "+$it" } ?: ""
        return "reason=$reason, uuidSuffix=$uuidSuffix, group=${context.groupPath ?: "<root>"}, " +
            "hasPasskey=${analysis.hasPasskeyFields}, hasTitle=${analysis.hasTitle}, " +
            "hasUser=${analysis.hasUsername}, hasPassword=${analysis.hasPassword}, " +
            "hasUrl=${analysis.hasUrl}, hasNotes=${analysis.hasNotes}, fields=$fields$moreFields"
    }

    private fun buildPasswordEntryData(
        databaseId: Long,
        databaseName: String,
        entries: List<EntryTraversalContext>,
        hasRecycleBinMeta: Boolean,
        resolutionContext: KeePassEntryResolutionContext?
    ): List<KeePassEntryData> {
        val skipCounts = mutableMapOf<KeePassPasswordSkipReason, Int>()
        var passkeyFieldCount = 0
        var importedWithPasskeyFields = 0
        val skippedSamples = mutableListOf<String>()
        val data = entries.mapNotNull { context ->
            val analysis = analyzePasswordEntry(
                entry = context.entry,
                groupPath = context.groupPath,
                groupUuid = context.groupUuid,
                isInRecycleBinByMeta = context.isInRecycleBinByMeta,
                hasRecycleBinMeta = hasRecycleBinMeta,
                resolutionContext = resolutionContext
            )
            if (analysis.hasPasskeyFields) {
                passkeyFieldCount++
            }
            if (analysis.data != null && analysis.hasPasskeyFields) {
                importedWithPasskeyFields++
            }
            analysis.skipReason?.let { reason ->
                skipCounts[reason] = (skipCounts[reason] ?: 0) + 1
                if (skippedSamples.size < 8) {
                    skippedSamples += buildPasswordEntrySkipSample(context, analysis, reason)
                }
            }
            analysis.data
        }
        Log.i(
            TAG,
            "KeePass password sync summary: databaseId=$databaseId, " +
                "total=${entries.size}, imported=${data.size}, passkeyFieldEntries=$passkeyFieldCount, " +
                "importedWithPasskeyFields=$importedWithPasskeyFields, " +
                "skippedSecureItem=${skipCounts[KeePassPasswordSkipReason.MONICA_SECURE_ITEM] ?: 0}, " +
                "skippedPurePasskey=${skipCounts[KeePassPasswordSkipReason.PURE_PASSKEY] ?: 0}, " +
                "skippedTemplate=${skipCounts[KeePassPasswordSkipReason.TEMPLATE] ?: 0}, " +
                "skippedEmpty=${skipCounts[KeePassPasswordSkipReason.EMPTY] ?: 0}"
        )
        if (data.isEmpty() || skipCounts.isNotEmpty()) {
            Log.i(TAG, "KeePass password sync skippedSampleCount=${skippedSamples.size}")
        }
        return data
    }

    private suspend fun entryToSecureItemData(
        entry: Entry,
        keePassDatabase: KeePassDatabase,
        databaseId: Long,
        groupPath: String?,
        groupUuid: UUID?,
        isInRecycleBinByMeta: Boolean,
        hasRecycleBinMeta: Boolean,
        allowedTypes: Set<ItemType>?,
        resolutionContext: KeePassEntryResolutionContext? = null
    ): KeePassSecureItemData? {
        val payload = resolveMonicaSecureItemPayload(entry, resolutionContext)
        if (payload != null && (allowedTypes == null || payload.type in allowedTypes)) {
            val itemType = payload.type

            val itemData = payload.data

            val title = getStandardTitle(entry, resolutionContext)
            val notes = if (itemType == ItemType.NOTE && FIELD_MONICA_ITEM_NOTES in entry.fields.keys)
                getFieldValue(entry, FIELD_MONICA_ITEM_NOTES, resolutionContext)
            else getStandardNotes(entry, resolutionContext)
            val legacyImagePaths = getFieldValue(entry, FIELD_MONICA_IMAGE_PATHS, resolutionContext)
            val imagePaths = hydrateSecureItemImagePaths(
                itemType = itemType,
                entry = entry,
                keePassDatabase = keePassDatabase,
                legacyImagePaths = legacyImagePaths
            )
            val isFavorite = getFieldValue(entry, FIELD_MONICA_IS_FAVORITE, resolutionContext).toBoolean()
            val sourceMonicaId = getFieldValue(entry, FIELD_MONICA_ITEM_ID, resolutionContext).toLongOrNull()
            val now = Date()
        val sourceDates = takagi.ru.monica.keepass.resolveKeePassEntryDates(entry.times?.creationTime?.toEpochMilli(), entry.times?.lastModificationTime?.toEpochMilli())
            val inRecycleBin = resolveRecycleBinFlag(
                groupPath = groupPath,
                isInRecycleBinByMeta = isInRecycleBinByMeta,
                hasRecycleBinMeta = hasRecycleBinMeta
            )

            return KeePassSecureItemData(
                item = SecureItem(
                    id = 0,
                    itemType = itemType,
                    title = title.ifBlank { "Untitled" },
                    notes = notes,
                    isFavorite = isFavorite,
                    createdAt = sourceDates.first,
                    updatedAt = sourceDates.second,
                    itemData = itemData,
                    imagePaths = imagePaths,
                    keepassDatabaseId = databaseId,
                    keepassGroupPath = groupPath,
                    keepassEntryUuid = entry.uuid.toString(),
                    keepassGroupUuid = groupUuid?.toString(),
                    isDeleted = inRecycleBin,
                    deletedAt = if (inRecycleBin) now else null
                ),
                sourceMonicaId = sourceMonicaId,
                isInRecycleBin = inRecycleBin
            )
        }

        val allowTotp = allowedTypes == null || allowedTypes.contains(ItemType.TOTP)
        if (!allowTotp) return null

        val parsedTotp = parseStandardTotpFromEntry(entry, resolutionContext) ?: return null
        val title = getStandardTitle(entry, resolutionContext)
        val notes = getStandardNotes(entry, resolutionContext)
        val now = Date()
        val sourceDates = takagi.ru.monica.keepass.resolveKeePassEntryDates(entry.times?.creationTime?.toEpochMilli(), entry.times?.lastModificationTime?.toEpochMilli())
        val inRecycleBin = resolveRecycleBinFlag(
            groupPath = groupPath,
            isInRecycleBinByMeta = isInRecycleBinByMeta,
            hasRecycleBinMeta = hasRecycleBinMeta
        )
        val fallbackTitle = parsedTotp.issuer.ifBlank { parsedTotp.accountName }.ifBlank { "Untitled" }

        return KeePassSecureItemData(
            item = SecureItem(
                id = 0,
                itemType = ItemType.TOTP,
                title = title.ifBlank { fallbackTitle },
                notes = notes,
                isFavorite = false,
                createdAt = sourceDates.first,
                updatedAt = sourceDates.second,
                itemData = Json.encodeToString(TotpData.serializer(), parsedTotp),
                imagePaths = "",
                keepassDatabaseId = databaseId,
                keepassGroupPath = groupPath,
                keepassEntryUuid = entry.uuid.toString(),
                keepassGroupUuid = groupUuid?.toString(),
                isDeleted = inRecycleBin,
                deletedAt = if (inRecycleBin) now else null
            ),
            sourceMonicaId = getFieldValue(entry, FIELD_MONICA_ITEM_ID, resolutionContext).toLongOrNull(),
            isInRecycleBin = inRecycleBin
        )
    }

    private fun buildStructuredSecureItemDataFromEntry(
        itemType: ItemType,
        entry: Entry,
        resolutionContext: KeePassEntryResolutionContext?
    ): String? {
        return when (itemType) {
            ItemType.BANK_CARD -> KeePassBankCardFieldCodec.buildBankCardItemDataFromEntry(entry, resolutionContext)
            ItemType.NOTE -> Json.encodeToString(takagi.ru.monica.data.model.NoteData.serializer(),
                takagi.ru.monica.data.model.NoteData(content = getStandardNotes(entry, resolutionContext)))
            else -> null
        }
    }

    private fun resolveMonicaSecureItemPayload(
        entry: Entry,
        resolutionContext: KeePassEntryResolutionContext?
    ): KeePassSecureItemPayload? {
        val type = getFieldValue(entry, FIELD_MONICA_ITEM_TYPE, resolutionContext)
        if (type.isBlank()) return null
        return KeePassSecureItemPayload.resolve(
            typeName = type,
            raw = getFieldValue(entry, FIELD_MONICA_ITEM_DATA, resolutionContext),
            standardTotp = if (type.trim().equals("TOTP", true)) parseStandardTotpFromEntry(entry, resolutionContext) else null,
            rebuild = { buildStructuredSecureItemDataFromEntry(it, entry, resolutionContext) }
        )
    }

    private fun entryToPasskey(
        entry: Entry,
        databaseId: Long,
        groupPath: String?,
        groupUuid: UUID?,
        resolutionContext: KeePassEntryResolutionContext? = null
    ): PasskeyEntry? {
        if (isMonicaConflictCopy(entry, resolutionContext)) {
            return null
        }
        val title = getFieldValue(entry, "Title", resolutionContext)
        val notes = getFieldValue(entry, "Notes", resolutionContext)
        val rawCredentialId = getFieldValue(entry, FIELD_MONICA_PASSKEY_CREDENTIAL_ID, resolutionContext)
        val rawPayload = getFieldValue(entry, FIELD_MONICA_PASSKEY_DATA, resolutionContext)
        val decoded = if (rawCredentialId.isBlank() && rawPayload.isBlank()) {
            null
        } else {
            KeePassPasskeySyncCodec.decode(
                raw = rawPayload,
                databaseId = databaseId,
                groupPath = groupPath,
                groupUuid = groupUuid?.toString()
            )
        }

        val passkey = decoded?.copy(
            credentialId = rawCredentialId.ifBlank { decoded.credentialId },
            keepassDatabaseId = databaseId,
            keepassGroupPath = groupPath,
            bitwardenVaultId = null,
            bitwardenFolderId = null,
            bitwardenCipherId = null,
            syncStatus = "NONE",
            passkeyMode = PasskeyEntry.MODE_KEEPASS_COMPAT
        ) ?: KeePassDxPasskeyCodec.decode(
            getField = { key -> getFieldValue(entry, key, resolutionContext) },
            title = title,
            notes = notes,
            databaseId = databaseId,
            groupPath = groupPath,
            groupUuid = groupUuid?.toString(),
            createdAt = entry.times?.creationTime?.toEpochMilli() ?: System.currentTimeMillis(),
            lastUsedAt = entry.times?.lastAccessTime?.toEpochMilli()
                ?: entry.times?.creationTime?.toEpochMilli()
                ?: System.currentTimeMillis(),
            useCount = entry.times?.usageCount ?: 0
        )

        return passkey?.copy(
            keepassDatabaseId = databaseId,
            keepassGroupPath = groupPath,
            bitwardenVaultId = null,
            bitwardenFolderId = null,
            bitwardenCipherId = null,
            syncStatus = "NONE",
            passkeyMode = PasskeyEntry.MODE_KEEPASS_COMPAT
        )?.let { PasskeyPrivateKeyStore.protectPasskey(context, it) }
    }

    private fun resolveRecycleBinFlag(
        groupPath: String?,
        isInRecycleBinByMeta: Boolean,
        hasRecycleBinMeta: Boolean
    ): Boolean {
        // A group name is ordinary user content; only the database's recycle-bin UUID is authoritative.
        return isInRecycleBinByMeta
    }

    private fun resolveEntryPassword(
        entry: Entry,
        resolutionContext: KeePassEntryResolutionContext? = null
    ): String = getStandardPassword(entry, resolutionContext)

    private fun getStandardTitle(
        entry: Entry,
        resolutionContext: KeePassEntryResolutionContext? = null
    ): String = getFieldValueIgnoreCase(entry, resolutionContext, "Title", "Name")

    private fun getStandardUsername(
        entry: Entry,
        resolutionContext: KeePassEntryResolutionContext? = null
    ): String = getFieldValueIgnoreCase(entry, resolutionContext, "UserName", "Username", "User", "Login")

    private fun getStandardPassword(
        entry: Entry,
        resolutionContext: KeePassEntryResolutionContext? = null
    ): String = KeePassFieldReferenceResolver.getPasswordFieldValue(entry, resolutionContext)

    private fun getStandardUrl(
        entry: Entry,
        resolutionContext: KeePassEntryResolutionContext? = null
    ): String = getFieldValueIgnoreCase(entry, resolutionContext, "URL", "Url", "Website", "URI")

    private fun getStandardNotes(
        entry: Entry,
        resolutionContext: KeePassEntryResolutionContext? = null
    ): String = getFieldValueIgnoreCase(entry, resolutionContext, "Notes", "Note", "Comment")

    private fun getFieldValue(
        entry: Entry,
        key: String,
        resolutionContext: KeePassEntryResolutionContext? = null
    ): String {
        return KeePassFieldReferenceResolver.getFieldValue(entry, key, resolutionContext)
    }

    private fun getFieldValueIgnoreCase(
        entry: Entry,
        resolutionContext: KeePassEntryResolutionContext? = null,
        vararg keys: String
    ): String {
        return KeePassFieldReferenceResolver.getFieldValueIgnoreCase(
            entry = entry,
            context = resolutionContext,
            *keys
        )
    }

    private fun isEnhancedEntryTemplate(
        entry: Entry,
        title: String,
        username: String,
        password: String,
        url: String,
        notes: String,
        resolutionContext: KeePassEntryResolutionContext? = null
    ): Boolean {
        val templateFlag = getFieldValue(entry, FIELD_KEEPASS_XC_TEMPLATE, resolutionContext)
            .trim()
            .lowercase(Locale.ROOT)
        if (templateFlag.isEmpty() || templateFlag == "0" || templateFlag == "false") {
            return false
        }
        if (title.isBlank() || username.isNotBlank() || password.isNotBlank() || url.isNotBlank() || notes.isNotBlank()) {
            return false
        }

        val standardFields = setOf("Title", "UserName", "Password", "URL", "Notes")
        val hasFilledUserField = entry.fields.keys.any { key ->
            key !in standardFields &&
                !key.startsWith("_etm_") &&
                getFieldValue(entry, key, resolutionContext).isNotBlank()
        }
        return !hasFilledUserField
    }

    private fun isPasskeyEntry(
        entry: Entry,
        resolutionContext: KeePassEntryResolutionContext? = null
    ): Boolean {
        if (getFieldValue(entry, FIELD_MONICA_PASSKEY_CREDENTIAL_ID, resolutionContext).isNotBlank()) {
            return true
        }
        if (getFieldValue(entry, FIELD_MONICA_PASSKEY_DATA, resolutionContext).isNotBlank()) {
            return true
        }
        return KeePassDxPasskeyCodec.isPasskey { key ->
            getFieldValue(entry, key, resolutionContext)
        }
    }

    private fun isMonicaConflictCopy(
        entry: Entry,
        resolutionContext: KeePassEntryResolutionContext? = null
    ): Boolean {
        val marker = getFieldValue(entry, FIELD_MONICA_CONFLICT_COPY, resolutionContext)
            .trim()
            .lowercase(Locale.ROOT)
        return marker == "true" || marker == "1" || marker == "yes"
    }

    private fun parseStandardTotpFromEntry(
        entry: Entry,
        resolutionContext: KeePassEntryResolutionContext? = null
    ): TotpData? {
        val hasStandardFields = entry.fields.keys.any(KeePassTotpCodec::isOtpField)
        val stored = getFieldValue(entry, FIELD_MONICA_TOTP_DATA, resolutionContext)
        if (!hasStandardFields && stored.isBlank()) return null
        val standard = if (!hasStandardFields) null else KeePassTotpCodec.parseFields(
            getField = { getFieldValueIgnoreCase(entry, resolutionContext, it) },
            issuer = getStandardTitle(entry, resolutionContext),
            accountName = getStandardUsername(entry, resolutionContext),
            link = getStandardUrl(entry, resolutionContext)
        )
        return KeePassSecureItemPayload.resolveTotp(stored, standard)
    }

    private fun buildResolutionContext(
        keePassDatabase: KeePassDatabase
    ): KeePassEntryResolutionContext? {
        val entries = { entrySequence(keePassDatabase.content.group) }
        if (!entries().any(::containsReferenceToken)) return null
        return KeePassFieldReferenceResolver.buildContext(entries().asIterable())
    }

    private fun containsReferenceToken(entry: Entry): Boolean {
        return entry.fields.values.any { value ->
            runCatching { value.content.contains("{REF:", ignoreCase = true) }
                .getOrDefault(false)
        }
    }

    private fun collectGroups(
        group: Group,
        parentPathKey: String,
        depth: Int,
        result: MutableList<KeePassGroupInfo>,
        recycleBinUuid: UUID?,
        includeRecycleBin: Boolean,
        parentInRecycleBin: Boolean,
        parentUuid: String? = null,
    ) {
        val inRecycleBin = parentInRecycleBin || (recycleBinUuid != null && group.uuid == recycleBinUuid)
        if (!includeRecycleBin && inRecycleBin) {
            return
        }
        val name = group.name.ifBlank { "(未命名)" }
        val currentPathKey = buildKeePassPathKey(parentPathKey, name)
        val currentDisplayPath = decodeKeePassPathForDisplay(currentPathKey)
        result.add(
            KeePassGroupInfo(
                name = name,
                path = currentPathKey,
                uuid = group.uuid.toString(),
                depth = depth,
                displayPath = currentDisplayPath,
                parentUuid = parentUuid
            )
        )
        group.groups.forEach { child ->
            collectGroups(
                group = child,
                parentPathKey = currentPathKey,
                depth = depth + 1,
                result = result,
                recycleBinUuid = recycleBinUuid,
                includeRecycleBin = includeRecycleBin,
                parentInRecycleBin = inRecycleBin,
                parentUuid = group.uuid.toString(),
            )
        }
    }

    private fun buildGroupInfoList(
        keePassDatabase: KeePassDatabase,
        includeRecycleBin: Boolean
    ): List<KeePassGroupInfo> {
        val recycleBinUuid = resolveRecycleBinUuid(keePassDatabase.content.meta)
        val groups = mutableListOf<KeePassGroupInfo>()
        keePassDatabase.content.group.groups.forEach { group ->
            collectGroups(
                group = group,
                parentPathKey = "",
                depth = 0,
                result = groups,
                recycleBinUuid = recycleBinUuid,
                includeRecycleBin = includeRecycleBin,
                parentInRecycleBin = false
            )
        }
        return groups.sortedBy { it.displayPath }
    }

    private suspend fun <T> mutateDatabase(
        databaseId: Long,
        forceSyncWrite: Boolean = false,
        deferRemoteUpload: Boolean = false,
        checkWriteAuthorization: (() -> Unit)? = null,
        verifySourceBeforeWrite: Boolean = false,
        mutation: (LoadedDatabase) -> MutationPlan<T>
    ): T {
        val request = nativeRecordCountCache.capture(databaseId)
        val mutationContext = currentCoroutineContext()
        val checkMutation: () -> Unit = {
            mutationContext.ensureActive()
            if (request.authorized) checkSyncSession(request)
            checkWriteAuthorization?.invoke()
        }
        return withDatabaseMutationLocks(listOf(databaseId), localOnly = deferRemoteUpload) {
            try {
                checkMutation()
                if (forceSyncWrite && shouldForceReloadForWrite(databaseId)) {
                    invalidateLoadedDatabaseCache(databaseId)
                }
                val loaded = getCachedLoadedDatabase(databaseId) ?: loadDatabase(databaseId)
                checkMutation()
                val plan = mutation(loaded)
                writeDatabase(
                    database = loaded.database,
                    credentials = loaded.credentials,
                    keePassDatabase = plan.updatedDatabase,
                    sourceEtag = loaded.sourceEtag,
                    sourceLastModified = loaded.sourceLastModified,
                    expectedSourceRevision = loaded.sourceRevision,
                    beforeRemoteUpload = plan.beforeRemoteUpload,
                    deferredChanges = if (deferRemoteUpload) requireNotNull(plan.deferredChanges) else null,
                    checkWriteAuthorization = checkMutation,
                    verifySourceBeforeWrite = verifySourceBeforeWrite,
                )
                plan.afterWrite?.invoke(loaded.database, plan.updatedDatabase)
                plan.result
            } catch (e: Exception) {
                invalidateLoadedDatabaseCache(databaseId)
                if (e is CancellationException) throw e
                throw logMutationFailure("mutateDatabase", databaseId, e)
            }
        }
    }

    private fun shouldForceReloadForWrite(databaseId: Long): Boolean {
        val cached = synchronized(loadedDatabaseCache) { loadedDatabaseCache[databaseId] } ?: return false
        return cached.loaded.sourceSignature == null
    }

    private suspend fun loadDatabase(databaseId: Long): LoadedDatabase {
        val requestScope = nativeRecordCountCache.capture(databaseId)
        // Independently authorized readers may run while the main app is locked.
        // Their decoded entries must not warm the main session's shared caches.
        val sessionCache = if (requestScope.authorized) nativeSessionCache else newSessionCache()
        val bundleCache = if (requestScope.authorized) nativeProjectionBundleCache else KeePassNativeProjectionBundleCache()
        getCachedLoadedDatabase(databaseId, requestScope)?.let {
            if (nativeRecordCountCache.count(databaseId) == null) publishRecordCount(it, requestScope)
            return it
        }
        return loadMutexForDatabase(databaseId).withLock {
            val cachedScope = requestScope.copy(invalidationVersion = nativeRecordCountCache.capture(databaseId).invalidationVersion)
            getCachedLoadedDatabase(databaseId, cachedScope)?.let {
                if (nativeRecordCountCache.count(databaseId) == null) publishRecordCount(it, cachedScope)
                return@withLock it
            }
            // Cache validation may invalidate the source; keep the request's original lock epochs.
            val recordCountScope = requestScope.copy(invalidationVersion = nativeRecordCountCache.capture(databaseId).invalidationVersion)
            val database = dao.getDatabaseById(databaseId) ?: throw Exception(strings.get(R.string.keepass_connection_status_missing))
            val credentials = buildCredentials(database)
            val source = openDatabaseStreamSource(database)
            try {
                val (keePassDatabase, resolvedCredentials) = decodeDatabaseWithFallback(
                    source = source,
                    credentialsResolution = credentials,
                    sourceLabel = "databaseId=$databaseId",
                    sourceName = database.resolvedActiveFilePath()
                )
            check(nativeRecordCountCache.capture(databaseId) == recordCountScope) { "KeePass session changed during read" }
            val nativeSession = sessionCache.deferred(
                databaseId = database.id,
                sourceRevision = source.revision,
                database = keePassDatabase
            )
            val loaded = LoadedDatabase(
                database = database,
                credentials = resolvedCredentials,
                keePassDatabase = keePassDatabase,
                nativeSession = nativeSession,
                nativeBrowser = lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
                    KeePassNativeBrowserBuilder.build(nativeSession.value)
                },
                projectionBundle = bundleCache.deferred(nativeSession),
                sourceEtag = source.etag,
                sourceLastModified = source.lastModified,
                sourceSignature = currentSourceSignature(database),
                sourceRevision = source.revision
            )
            cacheLoadedDatabase(loaded, recordCountScope)
            check(nativeRecordCountCache.capture(databaseId) == recordCountScope) { "KeePass session changed during read" }
            loaded
            } finally {
                source.close()
            }
        }
    }

    private suspend fun decodeDatabase(
        bytes: ByteArray,
        credentials: Credentials,
        sourceName: String? = null,
        logFailure: Boolean = true
    ): KeePassDatabase {
        return withContext(decodeDispatcher) {
            withGlobalDecodeLock {
                try {
                    KeePassFormatInspector.ensureKdbxSupported(bytes = bytes, sourceName = sourceName, strings = strings)
                    KeePassCodecSupport.decode(ByteArrayInputStream(bytes), credentials)
                } catch (t: Throwable) {
                    val mapped = normalizeError(t)
                    if (logFailure) {
                        Log.e(
                            TAG,
                            "KDBX decode failed code=${(mapped as? KeePassOperationException)?.code ?: KeePassErrorCode.IO_READ_WRITE_FAILED}. ${databaseHeaderSummary(bytes)}",
                            mapped
                        )
                    }
                    throw mapped
                }
            }
        }
    }

    private suspend fun decodeDatabaseWithFallback(
        bytes: ByteArray,
        credentialsResolution: CredentialsResolution,
        sourceLabel: String,
        sourceName: String? = null
    ): Pair<KeePassDatabase, Credentials> {
        val candidates = credentialsResolution.candidates
        if (candidates.isEmpty()) {
            throw IllegalStateException(strings.get(R.string.keepass_error_no_credentials))
        }

        var lastError: Throwable? = null
        val attemptedLabels = mutableListOf<String>()
        candidates.forEachIndexed { index, candidate ->
            val isLast = index == candidates.lastIndex
            attemptedLabels += candidate.label
            try {
                val database = decodeDatabase(
                    bytes = bytes,
                    credentials = candidate.credentials,
                    sourceName = sourceName,
                    logFailure = isLast
                )
                if (index > 0) {
                    Log.w(
                        TAG,
                        "KDBX decoded using credential fallback ($sourceLabel, candidate=${candidate.label})"
                    )
                }
                return database to candidate.credentials
            } catch (error: Throwable) {
                val mapped = normalizeError(error)
                lastError = mapped
                val isInvalidCredential =
                    mapped is KeePassOperationException &&
                        mapped.code == KeePassErrorCode.INVALID_CREDENTIAL
                if (!isInvalidCredential || isLast) {
                    throw mapped
                }
            }
        }

        val allInvalidCredential = lastError is KeePassOperationException &&
            (lastError as KeePassOperationException).code == KeePassErrorCode.INVALID_CREDENTIAL
        if (allInvalidCredential) {
            throw KeePassOperationException(
                code = KeePassErrorCode.INVALID_CREDENTIAL,
                message = KeePassCredentialSupport.buildInvalidCredentialMessage(attemptedLabels, strings = strings),
                cause = lastError
            )
        }

        throw (lastError ?: KeePassOperationException(
            code = KeePassErrorCode.IO_READ_WRITE_FAILED,
            message = strings.get(R.string.runtime_kdbx_decode_failed)
        ))
    }

    private suspend fun decodeDatabaseWithFallback(
        source: DatabaseStreamSource,
        credentialsResolution: CredentialsResolution,
        sourceLabel: String,
        sourceName: String? = null,
    ): Pair<KeePassDatabase, Credentials> {
        val candidates = credentialsResolution.candidates
        if (candidates.isEmpty()) throw IllegalStateException(strings.get(R.string.keepass_error_no_credentials))
        var lastError: Throwable? = null
        val attemptedLabels = mutableListOf<String>()
        candidates.forEachIndexed { index, candidate ->
            val isLast = index == candidates.lastIndex
            attemptedLabels += candidate.label
            try {
                val database = decodeDatabase(
                    input = source.openStream(),
                    credentials = candidate.credentials,
                    header = source.header,
                    sourceName = sourceName,
                    logFailure = isLast,
                )
                if (index > 0) {
                    Log.w(TAG, "KDBX stream decoded using credential fallback ($sourceLabel, candidate=${candidate.label})")
                }
                return database to candidate.credentials
            } catch (error: Throwable) {
                val mapped = normalizeError(error)
                lastError = mapped
                val invalid = mapped is KeePassOperationException &&
                    mapped.code == KeePassErrorCode.INVALID_CREDENTIAL
                if (!invalid || isLast) throw mapped
            }
        }
        if (lastError is KeePassOperationException &&
            (lastError as KeePassOperationException).code == KeePassErrorCode.INVALID_CREDENTIAL
        ) {
            throw KeePassOperationException(
                code = KeePassErrorCode.INVALID_CREDENTIAL,
                message = KeePassCredentialSupport.buildInvalidCredentialMessage(attemptedLabels, strings = strings),
                cause = lastError,
            )
        }
        throw (lastError ?: KeePassOperationException(
            code = KeePassErrorCode.IO_READ_WRITE_FAILED,
            message = strings.get(R.string.runtime_kdbx_decode_failed),
        ))
    }

    private fun databaseHeaderSummary(bytes: ByteArray): String {
        val headerLength = bytes.size.coerceAtMost(16)
        val headerHex = buildString {
            for (index in 0 until headerLength) {
                if (index > 0) append(' ')
                append(String.format(Locale.US, "%02X", bytes[index].toInt() and 0xFF))
            }
        }
        return "bytes=${bytes.size}, header[$headerLength]=$headerHex"
    }

    private fun buildCredentials(
        database: LocalKeePassDatabase,
        passwordOverride: String? = null,
        keyFileUriOverride: Uri? = null
    ): CredentialsResolution {
        val encryptedDbPassword = database.encryptedPassword
        val kdbxPassword = passwordOverride ?: (encryptedDbPassword?.let { securityManager.decryptData(it) } ?: "")
        val pending = if (passwordOverride == null && keyFileUriOverride == null) {
            credentialTransitionStore.read(database.id)
        } else {
            null
        }
        val currentCandidates = runCatching {
            val keyFileBytes = keyFileUriOverride?.let(::readKeyFileBytes) ?: keyFileStore.read(database)
            resolveCredentials(kdbxPassword, keyFileBytes).candidates
        }.getOrElse { error ->
            if (pending == null) {
                throw KeePassOperationException(
                    code = KeePassErrorCode.KEY_FILE_UNAVAILABLE,
                    message = context.getString(
                        takagi.ru.monica.R.string.local_keepass_key_file_unavailable_error
                    ),
                    cause = error,
                )
            }
            Log.w(TAG, "Registered KeePass key file is unavailable; trying pending credential transition", error)
            emptyList()
        }
        val pendingCandidates = pending
            ?.let { credentials ->
                KeePassCredentialSupport.buildCredentialCandidates(
                    password = credentials.password,
                    keyFileBytes = credentials.keyFileBytes
                ).map { candidate -> candidate.copy(label = "pending/${candidate.label}") }
            }
            .orEmpty()
        return CredentialsResolution(candidates = currentCandidates + pendingCandidates)
    }

    private fun buildCredentialsFromRaw(password: String, keyFileUri: Uri? = null): CredentialsResolution {
        val keyFileBytes = keyFileUri?.let { uri ->
            readKeyFileBytes(uri)
        }
        return resolveCredentials(password, keyFileBytes)
    }

    private fun readKeyFileBytes(uri: Uri): ByteArray {
        return context.contentResolver.readKeePassKeyFileBytes(
            uri = uri,
            unavailableMessage = context.getString(
                takagi.ru.monica.R.string.local_keepass_key_file_unavailable_error
            )
        )
    }

    private fun readBytesFromUri(uri: Uri, missingMessage: String): ByteArray {
        return try {
            openExternalInputBytes(uri)
                ?: throw FileNotFoundException(missingMessage)
        } catch (t: Throwable) {
            throw normalizeError(t)
        }
    }

    private fun openExternalInputBytes(uri: Uri): ByteArray? {
        val descriptorBytes = runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { descriptor ->
                ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { input ->
                    input.readBytes()
                }
            }
        }.onFailure { error ->
            Log.w(TAG, "openFileDescriptor r failed, retry with input stream", error)
        }.getOrNull()
        if (descriptorBytes != null) return descriptorBytes

        return context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
    }

    private fun openExternalInputStream(uri: Uri): InputStream? {
        val descriptor = runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.let { fd ->
                ParcelFileDescriptor.AutoCloseInputStream(fd)
            }
        }.getOrNull()
        return descriptor ?: context.contentResolver.openInputStream(uri)
    }

    private fun openDatabaseStreamSource(database: LocalKeePassDatabase): DatabaseStreamSource {
        return try {
            if (database.resolvedActiveStorageLocation() == KeePassStorageLocation.INTERNAL) {
                val file = File(context.filesDir, database.resolvedActiveFilePath())
                if (!file.isFile) throw FileNotFoundException(strings.get(R.string.keepass_operation_database_file_missing))
                DatabaseStreamSource(
                    openStream = { file.inputStream() },
                    header = readFileHeader(file),
                    revision = KeePassSourceSafety.revisionOf(file),
                )
            } else {
                val uri = Uri.parse(database.resolvedActiveFilePath())
                openUriStreamSource(uri, strings.get(R.string.storage_error_open_database))
            }
        } catch (t: Throwable) {
            throw normalizeError(t)
        }
    }

    private fun openUriStreamSource(uri: Uri, missingMessage: String): DatabaseStreamSource {
        val temporary = File.createTempFile("keepass-source-", ".kdbx", context.cacheDir)
        try {
            val revision = openExternalInputStream(uri)?.use { input ->
                temporary.outputStream().use { output -> KeePassSourceSafety.copyAndRevision(input, output) }
            } ?: throw FileNotFoundException(missingMessage)
            return DatabaseStreamSource(
                openStream = { temporary.inputStream() },
                header = readFileHeader(temporary),
                revision = revision,
                temporaryFile = temporary,
            )
        } catch (error: Throwable) {
            temporary.delete()
            throw error
        }
    }

    private suspend fun decodeDatabase(
        input: InputStream,
        credentials: Credentials,
        header: ByteArray,
        sourceName: String? = null,
        logFailure: Boolean = true,
    ): KeePassDatabase {
        return withContext(decodeDispatcher) {
            withGlobalDecodeLock {
                try {
                    KeePassFormatInspector.ensureKdbxSupportedHeader(header, sourceName, strings = strings)
                    input.use { stream ->
                        KeePassCodecSupport.decode(stream, credentials)
                    }
                } catch (t: Throwable) {
                    val mapped = normalizeError(t)
                    if (logFailure) {
                        Log.e(
                            TAG,
                            "KDBX stream decode failed code=${(mapped as? KeePassOperationException)?.code ?: KeePassErrorCode.IO_READ_WRITE_FAILED}. ${databaseHeaderSummary(header)}",
                            mapped,
                        )
                    }
                    throw mapped
                }
            }
        }
    }

    private fun readFileHeader(file: File, maxBytes: Int = 32): ByteArray {
        file.inputStream().use { input ->
            val buffer = ByteArray(maxBytes)
            val count = input.read(buffer)
            return if (count <= 0) ByteArray(0) else buffer.copyOf(count)
        }
    }

    private fun resolveCredentials(password: String, keyFileBytes: ByteArray?): CredentialsResolution {
        val candidates = KeePassCredentialSupport.buildCredentialCandidates(
            password = password,
            keyFileBytes = keyFileBytes
        )
        return CredentialsResolution(candidates = candidates)
    }

    private fun buildExactCredentials(password: String, keyFileBytes: ByteArray?): Credentials {
        return KeePassCredentialSupport.buildExactCredentials(password, keyFileBytes)
    }

    private fun cleanupUnreferencedInternalKeyFile(
        candidatePath: String?,
        retainedPath: String?,
        databaseId: Long
    ) {
        val path = candidatePath?.takeIf { it.isNotBlank() } ?: return
        if (path == retainedPath) return
        val stillReferenced = dao.getAllDatabasesSync().any { database ->
            database.id != databaseId && database.keyFileInternalPath == path
        }
        if (!stillReferenced) {
            runCatching { keyFileStore.deleteInternal(path) }
                .onFailure { error -> Log.w(TAG, "Unable to clean unused KeePass key-file copy", error) }
        }
    }

    private suspend fun updateStoredDatabaseMetadata(
        registration: LocalKeePassDatabase,
        database: KeePassDatabase
    ) {
        val options = inferCreationOptions(database)
        val meta = database.content.meta
        dao.updateDatabase(
            registration.copy(
                name = meta.name.ifBlank { registration.name },
                description = meta.description.takeIf { it.isNotBlank() },
                entryCount = countEntries(database.content.group),
                kdbxMajorVersion = options.formatVersion.majorVersion,
                cipherAlgorithm = options.cipherAlgorithm.name,
                kdfAlgorithm = options.kdfAlgorithm.name,
                kdfTransformRounds = options.transformRounds,
                kdfMemoryBytes = options.memoryBytes,
                kdfParallelism = options.parallelism,
                lastAccessedAt = System.currentTimeMillis()
            )
        )
    }

    private fun readDatabaseBytes(database: LocalKeePassDatabase): ByteArray {
        return readDatabaseSnapshot(database).bytes
    }

    private fun readDatabaseSnapshot(database: LocalKeePassDatabase): DatabaseSnapshot {
        return try {
            if (database.resolvedActiveStorageLocation() == KeePassStorageLocation.INTERNAL) {
                val file = File(context.filesDir, database.resolvedActiveFilePath())
                if (!file.exists()) throw FileNotFoundException(strings.get(R.string.keepass_operation_database_file_missing))
                val signature = DatabaseSourceSignature(
                    sizeBytes = file.length(),
                    lastModifiedEpochMs = file.lastModified()
                )
                val bytes = file.readBytes()
                DatabaseSnapshot(
                    bytes = bytes,
                    etag = null,
                    lastModified = null,
                    signature = signature,
                    revision = KeePassSourceSafety.revisionOf(bytes)
                )
            } else {
                val uri = Uri.parse(database.resolvedActiveFilePath())
                val bytes = readBytesFromUri(uri, strings.get(R.string.storage_error_open_database))
                DatabaseSnapshot(
                    bytes = bytes,
                    etag = null,
                    lastModified = null,
                    signature = null,
                    revision = KeePassSourceSafety.revisionOf(bytes)
                )
            }
        } catch (t: Throwable) {
            throw normalizeError(t)
        }
    }

    private suspend fun writeDatabase(
        database: LocalKeePassDatabase,
        credentials: Credentials,
        keePassDatabase: KeePassDatabase,
        sourceEtag: String? = null,
        sourceLastModified: String? = null,
        expectedSourceRevision: KeePassSourceRevision? = null,
        beforeRemoteUpload: (suspend (LocalKeePassDatabase, KeePassSourceRevision) -> Unit)? = null,
        deferredChanges: List<KeePassChangeSet>? = null,
        checkWriteAuthorization: (() -> Unit)? = null,
        verifySourceBeforeWrite: Boolean = false,
    ) {
        val recordCountScope = nativeRecordCountCache.capture(database.id)
        checkWriteAuthorization?.invoke()
        accessPolicy.requireWritable(database.id)
        encodeDatabaseArtifact(keePassDatabase).use { artifact ->
            val encodedRevision = artifact.revision
            if (ENABLE_POST_WRITE_DECODE_VERIFICATION) {
                decodeDatabase(
                    input = artifact.file.inputStream(),
                    credentials = credentials,
                    header = readFileHeader(artifact.file),
                )
            }
            checkWriteAuthorization?.invoke()
            accessPolicy.requireWritable(database.id)
            val checkBeforeCommit: (() -> Unit)? = if (checkWriteAuthorization != null || verifySourceBeforeWrite) {
                {
                    checkWriteAuthorization?.invoke()
                    accessPolicy.requireWritable(database.id)
                    if (verifySourceBeforeWrite) {
                        // This callback runs on the existing IO worker, immediately before replacing
                        // the source, after potentially slow provider/temporary-file preparation.
                        val current = requireNotNull(dao.getAllDatabasesSync().singleOrNull { it.id == database.id })
                        check(sameNativeSourceConfiguration(database, current)) { "KeePass source configuration changed" }
                        val actual = openDatabaseStreamSource(current).use { it.revision }
                        check(expectedSourceRevision != null && actual == expectedSourceRevision) { "KeePass source changed before autofill write" }
                    }
                    checkWriteAuthorization?.invoke()
                    accessPolicy.requireWritable(database.id)
                }
            } else null
            val queueUpload = deferredChanges != null && database.isRemoteSource()
            if (queueUpload) {
                commitPasswordWorkingCopy(database, artifact, recordCountScope, requireNotNull(expectedSourceRevision),
                    requireNotNull(deferredChanges), requireNotNull(checkBeforeCommit))
            } else if (database.resolvedActiveStorageLocation() == KeePassStorageLocation.INTERNAL) {
                writeInternal(database, artifact.file, checkBeforeCommit)
            } else {
                writeExternal(
                    database = database,
                    encodedFile = artifact.file,
                    targetRevision = encodedRevision,
                    expectedSourceRevision = expectedSourceRevision,
                    checkBeforeCommit = checkBeforeCommit,
                    preflightSource = verifySourceBeforeWrite,
                )
            }
            var resolvedSourceEtag = sourceEtag
            var resolvedSourceLastModified = sourceLastModified
            var resolvedDatabase = keePassDatabase
            var persistedRevision = encodedRevision
            if (database.isRemoteSource() && !queueUpload) {
                beforeRemoteUpload?.invoke(database, encodedRevision)
                val bytes = artifact.readBytes()
                val syncOutcome = syncRemoteWorkingCopy(
                    scope = recordCountScope,
                    database = database,
                    credentials = credentials,
                    bytes = bytes,
                    sourceRevision = encodedRevision,
                )
                if (syncOutcome != null) {
                    resolvedSourceEtag = syncOutcome.writeResult.etag
                    resolvedSourceLastModified = syncOutcome.writeResult.lastModified?.toString()
                    resolvedDatabase = syncOutcome.finalDatabase
                    persistedRevision = syncOutcome.finalRevision
                }
            }
            cachePersistedDatabase(
                database = database,
                credentials = credentials,
                keePassDatabase = resolvedDatabase,
                sourceRevision = persistedRevision,
                sourceEtag = resolvedSourceEtag,
                sourceLastModified = resolvedSourceLastModified,
                recordCountScope = recordCountScope,
            )
        }
    }

    private fun clearWorkingJournal(databaseId: Long) {
        try {
            workingJournal.complete(databaseId)
        } catch (error: Exception) {
            Log.w(TAG, "KeePass commit journal cleanup deferred", error)
        }
    }

    internal suspend fun recoverWorkingCopy(databaseId: Long) = withContext(Dispatchers.IO) {
        val scope = nativeRecordCountCache.capture(databaseId)
        mutationMutexForDatabase(databaseId).withLock { recoverWorkingCopyLocked(databaseId, scope) }
    }

    /** Run under the file mutex, before any other writer or upload receipt advances the revision. */
    private suspend fun recoverWorkingCopyLocked(databaseId: Long, scope: KeePassRecordCountCache.Scope) {
        if (!KeePassWorkingCopyJournal.exists(context, databaseId)) return
        checkSyncSession(scope)
        val save = workingJournal.read(databaseId) ?: return
        val room = PasswordDatabase.getDatabase(context)
        room.withTransaction {
            val database = requireNotNull(dao.getDatabaseById(databaseId))
            check(database.isRemoteSource() && workingBinding(database) == save.binding)
            val file = File(context.filesDir, requireNotNull(database.workingCopyPath))
            val actual = KeePassSourceSafety.revisionOf(file)
            val state = room.keepassRemoteSyncStateDao().getState(databaseId)
            checkSyncSession(scope)
            if (actual.sha256 == save.targetHash && state?.workingHash == save.targetHash) {
                // Room committed both the queue and hash before the previous process exited.
                return@withTransaction
            }
            check(state?.workingHash == null || state.workingHash == save.previousHash)
            if (actual.sha256 == save.previousHash) return@withTransaction
            check(actual.sha256 == save.targetHash) { "Unrecognized KeePass working copy" }
            check(state?.syncPhase != KeePassSyncPhase.CONFLICT && database.lastSyncStatus != KeePassSyncStatus.CONFLICT)
            accessPolicy.requireWritable(databaseId)
            enqueuePendingChangeSetsIfRemote(database, save.changes, actual)
            RemoteKeePassSyncService(dao, room.keepassRemoteSourceDao(), room.keepassRemoteSyncStateDao(), strings)
                .markLocalChanges(databaseId, actual.sha256)
            checkSyncSession(scope)
        }
        clearWorkingJournal(databaseId)
    }

    private suspend fun commitPasswordWorkingCopy(
        database: LocalKeePassDatabase,
        artifact: EncodedDatabaseArtifact,
        recordCountScope: KeePassRecordCountCache.Scope,
        expectedSourceRevision: KeePassSourceRevision,
        changes: List<KeePassChangeSet>,
        checkBeforeCommit: () -> Unit,
    ) {
        check(database.sourceId != null && !database.workingCopyPath.isNullOrBlank())
        val remoteDb = PasswordDatabase.getDatabase(context)
        val sync = RemoteKeePassSyncService(dao, remoteDb.keepassRemoteSourceDao(),
            remoteDb.keepassRemoteSyncStateDao(), strings)
        // Once the encrypted file is replaced, cancellation must not drop its upload state.
        withContext(NonCancellable) {
            remoteDb.withTransaction {
                checkSyncRegistration(recordCountScope, database)
                check(requireNotNull(dao.getDatabaseById(database.id)).passwordWriteAvailability().canOperate)
                val state = remoteDb.keepassRemoteSyncStateDao().getState(database.id)
                check(state?.syncPhase != KeePassSyncPhase.CONFLICT)
                check(state?.workingHash == null || state.workingHash == expectedSourceRevision.sha256)
                workingJournal.prepare(KeePassWorkingCopyJournal.Save(
                    database.id, workingBinding(database), expectedSourceRevision.sha256, artifact.revision.sha256, changes
                ))
                enqueuePendingChangeSetsIfRemote(database, changes, artifact.revision)
                sync.markLocalChanges(database.id, artifact.revision.sha256)
                writeInternal(database, artifact.file) {
                    val working = File(context.filesDir, database.workingCopyPath)
                    check(KeePassSourceSafety.revisionOf(working) == expectedSourceRevision) {
                        "KeePass working copy changed before save"
                    }
                    checkBeforeCommit()
                }
            }
            clearWorkingJournal(database.id)
            // A scheduling failure must not make the editor resubmit a committed entry.
            try {
                enqueueRemoteWorkingCopyUpload(database.id)
            } catch (error: Exception) {
                Log.w(TAG, "KeePass upload remains pending for the next unlock", error)
            }
        }
    }

    private fun cachePersistedDatabase(
        database: LocalKeePassDatabase,
        credentials: Credentials,
        keePassDatabase: KeePassDatabase,
        sourceRevision: KeePassSourceRevision,
        sourceEtag: String?,
        sourceLastModified: String?,
        recordCountScope: KeePassRecordCountCache.Scope,
    ) {
        val nativeSession = nativeSessionCache.deferred(
            databaseId = database.id,
            sourceRevision = sourceRevision,
            database = keePassDatabase,
        )
        cacheLoadedDatabase(
            LoadedDatabase(
                database = database,
                credentials = credentials,
                keePassDatabase = keePassDatabase,
                nativeSession = nativeSession,
                nativeBrowser = lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
                    KeePassNativeBrowserBuilder.build(nativeSession.value)
                },
                projectionBundle = nativeProjectionBundleCache.deferred(nativeSession),
                sourceEtag = sourceEtag,
                sourceLastModified = sourceLastModified,
                sourceSignature = currentSourceSignature(database),
                sourceRevision = sourceRevision,
            ),
            recordCountScope,
        )
    }

    private fun keePassPendingChangeRepository(): KeePassPendingChangeRepository {
        return KeePassPendingChangeRepository(
            PasswordDatabase.getDatabase(context).keepassPendingChangeDao()
        )
    }

    private suspend fun enqueuePendingChangeSetsIfRemote(
        database: LocalKeePassDatabase,
        changeSets: List<KeePassChangeSet>,
        workingRevision: KeePassSourceRevision
    ) {
        if (changeSets.isEmpty() || !database.isRemoteSource() || database.sourceId == null) {
            return
        }
        val remoteDb = PasswordDatabase.getDatabase(context)
        val syncState = remoteDb.keepassRemoteSyncStateDao().getState(database.id)
        val baseSnapshot = KeePassPendingChangeBaseSnapshot(
            remoteVersionToken = syncState?.remoteVersionToken,
            remoteEtag = syncState?.remoteEtag,
            remoteLastModified = syncState?.remoteLastModified,
            baseHash = syncState?.baseHash,
            workingHashAtChange = workingRevision.sha256
        )
        val repository = keePassPendingChangeRepository()
        changeSets.forEach { changeSet ->
            repository.enqueue(changeSet, baseSnapshot)
        }
    }

    private suspend fun syncRemoteWorkingCopy(
        database: LocalKeePassDatabase,
        credentials: Credentials,
        bytes: ByteArray,
        sourceRevision: KeePassSourceRevision,
        scope: KeePassRecordCountCache.Scope,
    ): RemoteSyncOutcome? {
        if (!database.isRemoteSource() || database.sourceId == null) {
            return null
        }

        val remoteDb = PasswordDatabase.getDatabase(context)
        val syncService = RemoteKeePassSyncService(
            databaseDao = dao,
            remoteSourceDao = remoteDb.keepassRemoteSourceDao(),
            syncStateDao = remoteDb.keepassRemoteSyncStateDao(),
            strings = strings,
        )
        val syncStateDao = remoteDb.keepassRemoteSyncStateDao()
        return try {
            val state = syncStateDao.getState(database.id)
            syncService.markLocalChanges(database.id, sourceRevision.sha256)
            if (state?.syncPhase == KeePassSyncPhase.CONFLICT) return null
            val remoteSource = remoteDb.keepassRemoteSourceDao().getSourceById(database.sourceId)
                ?: throw IllegalStateException(strings.get(R.string.keepass_error_remote_source_missing))
            val fileSource = createRemoteFileSource(database, remoteSource)
            val upload = fileSource.writeWorkingCopy(
                bytes, sourceRevision.sha256, state?.baseHash, state?.remoteEtag ?: state?.remoteVersionToken,
                remoteSource.itemId, strings, beforeWrite = { checkSyncRegistration(scope, database) }
            )
            val result = upload.receipt
            val verified = verifyRemoteKdbxWrite(
                database, fileSource, credentials, bytes, sourceRevision, "foreground-upload", upload.readBack, receipt = result
            )
            checkSyncRegistration(scope, database)
            updateRemoteSourceBindingIfNeeded(database, result)
            database.cacheCopyPath?.let { writeInternalRelative(it, verified.bytes) }
            syncService.markSynchronized(database.id, result.versionToken, result.etag, verified.hash, verified.hash)
            RemoteSyncOutcome(result, verified.bytes, verified.database, verified.revision)
        } catch (cancelled: CancellationException) {
            enqueueRemoteWorkingCopyUpload(database.id)
            throw cancelled
        } catch (error: Exception) {
            if (isRemoteVersionConflict(error)) {
                syncService.markConflict(
                    databaseId = database.id,
                    workingHash = sourceRevision.sha256,
                    failureMessage = error.message ?: strings.get(R.string.keepass_sync_both_changed)
                )
            } else {
                syncService.markSyncFailure(
                    databaseId = database.id,
                    failureCode = "REMOTE_WRITE_FAILED",
                    failureMessage = error.message ?: strings.get(R.string.keepass_operation_remote_sync_failed)
                )
                enqueueRemoteWorkingCopyUpload(database.id)
            }
            Log.w(TAG, "Remote working copy sync failed for db=${database.id}", error)
            null
        }
    }

    private fun enqueueRemoteWorkingCopyUpload(databaseId: Long) {
        val taskId = SyncDiagnostics.nextTaskId("kp-upload")
        val target = "keepass:$databaseId"
        val trigger = "REMOTE_WORKING_COPY_UPLOAD"
        SyncDiagnostics.queued(
            taskId = taskId,
            target = target,
            trigger = trigger,
            detail = "worker=true"
        )
        val startedAt = SyncDiagnostics.start(
            taskId = taskId,
            target = target,
            trigger = trigger,
            detail = "worker=true"
        )
        KeePassRemoteUploadWorker.enqueue(context, databaseId)
        SyncDiagnostics.success(
            taskId = taskId,
            target = target,
            trigger = trigger,
            startedAt = startedAt,
            detail = "worker_enqueued=true"
        )
    }

    /** Only an explicit editor for a writable, unlocked Drive vault may start a disposable probe. */
    internal suspend fun prepareDrivePasswordEdit(databaseId: Long) {
        val scope = nativeRecordCountCache.capture(databaseId)
        if (!scope.authorized || !isDatabaseUnlocked(databaseId) || isDatabaseReadOnly(databaseId)) return
        val database = dao.getDatabaseById(databaseId) ?: return
        if (database.sourceType != KeePassDatabaseSourceType.REMOTE_GOOGLE_DRIVE) return
        val sourceId = database.sourceId ?: return
        val db = PasswordDatabase.getDatabase(context)
        val state = db.keepassRemoteSyncStateDao().getState(databaseId) ?: return
        if (state.syncPhase == KeePassSyncPhase.CONFLICT || database.lastSyncStatus == KeePassSyncStatus.CONFLICT) return
        val source = db.keepassRemoteSourceDao().getSourceById(sourceId) ?: return
        val drive = createRemoteFileSource(database, source) as? GoogleDriveKeePassFileSource ?: return
        drive.prepareWrite(state.remoteEtag ?: state.remoteVersionToken, state.baseHash) {
            checkSyncRegistration(scope, database)
            check(isDatabaseUnlocked(databaseId))
            accessPolicy.requireWritable(databaseId)
        }
    }

    suspend fun flushPendingRemoteUpload(databaseId: Long): Boolean = withContext(Dispatchers.IO) {
        val scope = nativeRecordCountCache.capture(databaseId)
        if (!scope.authorized) return@withContext false
        remoteUploadMutex(databaseId).withLock {
            uploadRemoteWorkingCopyIfCurrentLocked(databaseId, scope)
        }
    }

    private suspend fun uploadRemoteWorkingCopyIfCurrentLocked(
        databaseId: Long,
        scope: KeePassRecordCountCache.Scope,
    ): Boolean {
        checkSyncSession(scope)
        val remoteDb = PasswordDatabase.getDatabase(context)
        val remoteSourceDao = remoteDb.keepassRemoteSourceDao()
        val syncStateDao = remoteDb.keepassRemoteSyncStateDao()
        val syncService = RemoteKeePassSyncService(
            databaseDao = dao,
            remoteSourceDao = remoteSourceDao,
            syncStateDao = syncStateDao,
            strings = strings,
        )
        val database = dao.getDatabaseById(databaseId)
        if (database == null || !database.isRemoteSource() || database.sourceId == null) {
            return false
        }
        val fileLock = mutationMutexForDatabase(databaseId)
        val pendingRepository = keePassPendingChangeRepository()
        val upload = fileLock.withLock {
            checkSyncRegistration(scope, database)
            recoverWorkingCopyLocked(databaseId, scope)
            val bytes = readRemoteWorkingCopyBytes(database) ?: return false
            val hash = GoogleDriveKeePassSupport.sha256Hex(bytes)
            val state = syncStateDao.getState(databaseId)
            if (state?.syncPhase == KeePassSyncPhase.CONFLICT || database.lastSyncStatus == KeePassSyncStatus.CONFLICT) return false
            if (state?.hasLocalChanges == false && state.workingHash == hash) return false
            if (state?.workingHash != null && state.workingHash != hash) return false
            val plan = KeePassPendingFlushPlanner(pendingRepository).prepare(databaseId)
            remoteDb.withTransaction {
                plan.blocked.forEach { pendingRepository.markBlocked(it.pendingId, "${it.reason}: ${it.message}") }
                plan.ready.forEach { pendingRepository.markInProgress(it.pendingId) }
                syncService.markUploadInProgress(databaseId, hash)
            }
            // A verified whole-file upload also covers retries whose backoff has not expired.
            val pendingIds = pendingRepository.getUnfinishedChangesByDatabase(databaseId).map { it.id }
            PendingUploadSnapshot(bytes, hash, state, plan, pendingIds)
        }
        val (workingBytes, workingHash, syncState, pendingPlan) = upload
        var conflictFileSource: KeePassFileSource? = null
        var boundItemId: String? = null
        try {
            val progress = VaultSyncReporter.forTarget(SyncTarget.KeePassDatabase(databaseId))
            progress?.report(VaultSyncStep.CONNECT)
            val remoteSource = remoteSourceDao.getSourceById(database.sourceId)
                ?: throw IllegalStateException(strings.get(R.string.keepass_error_remote_source_missing))
            val fileSource = createRemoteFileSource(database, remoteSource)
            conflictFileSource = fileSource
            boundItemId = remoteSource.itemId
            val expectedVersion = syncState?.remoteEtag ?: syncState?.remoteVersionToken
            val (decoded, preparedVersion) = coroutineScope {
                // Recovery can run without an editor. Overlap Drive setup with local verification,
                // but never send the working copy until the entire encrypted file has decoded.
                val prepared = if (fileSource is GoogleDriveKeePassFileSource && !syncState?.baseHash.isNullOrBlank()) {
                    async {
                        try {
                            fileSource.prepareWrite(expectedVersion, syncState?.baseHash) { checkSyncRegistration(scope, database) }
                        } catch (_: KeePassSourceChangedException) {
                            // writeWorkingCopy handles a moved revision, including lost receipts.
                            null
                        }
                    }
                } else null
                val local = decodeDatabaseWithFallback(workingBytes, buildCredentials(database), "worker-local")
                local to (prepared?.await() ?: expectedVersion)
            }
            val (workingDatabase, credentials) = decoded
            progress?.report(VaultSyncStep.UPLOAD)
            val written = fileSource.writeWorkingCopy(
                workingBytes, workingHash, syncState?.baseHash, preparedVersion,
                remoteSource.itemId, strings, beforeWrite = { checkSyncRegistration(scope, database) }
            )
            progress?.report(VaultSyncStep.VERIFY)
            val verifiedRemote = verifyRemoteKdbxWrite(
                database = database,
                fileSource = fileSource,
                credentials = credentials,
                expectedBytes = workingBytes,
                sourceLabel = "worker-upload",
                readBack = written.readBack,
                receipt = written.receipt,
                decodedUpload = workingDatabase
            )
            val writeResult = written.receipt
            fileLock.withLock {
                checkSyncRegistration(scope, database)
                recoverWorkingCopyLocked(databaseId, scope)
                updateRemoteSourceBindingIfNeeded(database, writeResult)
                finishVerifiedUpload(database, syncService, writeResult, verifiedRemote, upload.pendingIds)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            fileLock.withLock {
                checkSyncRegistration(scope, database)
                recoverWorkingCopyLocked(databaseId, scope)
                val latestHash = KeePassSourceSafety.revisionOf(File(context.filesDir, requireNotNull(database.workingCopyPath))).sha256
                val fileSource = conflictFileSource
                var rebaseFailure: Throwable? = null
                if (isRemoteVersionConflict(error) && fileSource != null) {
                    val rebaseResult = runCatching {
                        // Never replay a partial batch over a newer working copy.
                        val unfinished = pendingRepository.getUnfinishedChangesByDatabase(databaseId)
                        check(latestHash == workingHash && unfinished.map { it.id } == pendingPlan.ready.map { it.pendingId })
                        rebasePendingChangesOntoLatestRemote(
                            database = database,
                            boundItemId = boundItemId,
                            fileSource = fileSource,
                            syncService = syncService,
                            pendingPlan = pendingPlan,
                            originalWorkingHash = workingHash,
                            checkRegistration = { checkSyncRegistration(scope, database) },
                        )
                    }.onFailure { failure ->
                        rebaseFailure = failure
                    }.getOrNull()
                    if (rebaseResult != null) {
                        pendingPlan.ready.forEach { item ->
                            pendingRepository.markCompleted(item.pendingId)
                        }
                        val currentWorkingBytes = readRemoteWorkingCopyBytes(database)
                        val currentWorkingHash = currentWorkingBytes
                            ?.let { GoogleDriveKeePassSupport.sha256Hex(it) }
                            ?: rebaseResult.rebasedHash
                        if (currentWorkingHash == rebaseResult.rebasedHash) {
                            syncService.markSynchronized(
                                databaseId = database.id,
                                versionToken = rebaseResult.writeResult.versionToken,
                                etag = rebaseResult.writeResult.etag,
                                baseHash = rebaseResult.rebasedHash,
                                workingHash = rebaseResult.rebasedHash
                            )
                        } else {
                            syncService.markUploadedButLocalChanged(
                                databaseId = database.id,
                                versionToken = rebaseResult.writeResult.versionToken,
                                etag = rebaseResult.writeResult.etag,
                                baseHash = rebaseResult.rebasedHash,
                                workingHash = currentWorkingHash
                            )
                            enqueueRemoteWorkingCopyUpload(database.id)
                        }
                        return true
                    }
                    syncService.markConflict(
                        databaseId = database.id,
                        workingHash = latestHash,
                        failureMessage = rebaseFailure?.message
                            ?: error.message
                            ?: strings.get(R.string.keepass_sync_remote_changed)
                    )
                } else {
                    syncService.markLocalChanges(database.id, latestHash)
                    syncService.markSyncFailure(
                        databaseId = database.id,
                        failureCode = "REMOTE_BACKGROUND_UPLOAD_FAILED",
                        failureMessage = error.message ?: strings.get(R.string.keepass_operation_remote_sync_failed)
                    )
                }
                pendingPlan.ready.forEach { item ->
                    pendingRepository.markFailed(
                        id = item.pendingId,
                        error = rebaseFailure ?: error,
                        retryDelayMillis = PENDING_CHANGE_UPLOAD_RETRY_DELAY_MILLIS
                    )
                }
            }
            throw error
        }
        return true
    }

    private data class PendingUploadSnapshot(
        val bytes: ByteArray,
        val hash: String,
        val state: KeepassRemoteSyncState?,
        val pending: KeePassPendingFlushPlan,
        val pendingIds: List<Long>,
    )

    /** Called under the file lock. An older upload can only acknowledge its own snapshot. */
    private suspend fun finishVerifiedUpload(
        database: LocalKeePassDatabase,
        sync: RemoteKeePassSyncService,
        result: FileSourceWriteResult,
        verifiedRemote: RemoteKdbxVerification,
        pendingIds: List<Long>,
    ) {
        database.cacheCopyPath?.let { writeInternalRelative(it, verifiedRemote.bytes) }
        val file = File(context.filesDir, requireNotNull(database.workingCopyPath))
        val latest = KeePassSourceSafety.revisionOf(file).sha256
        PasswordDatabase.getDatabase(context).withTransaction {
            if (latest == verifiedRemote.hash) {
                sync.markSynchronized(database.id, result.versionToken, result.etag,
                    baseHash = verifiedRemote.hash, workingHash = verifiedRemote.hash)
            } else {
                sync.markUploadedButLocalChanged(database.id, result.versionToken, result.etag,
                    baseHash = verifiedRemote.hash, workingHash = latest)
            }
            keePassPendingChangeRepository().settleConflictChanges(database.id, pendingIds, discardLocalChanges = false)
        }
        if (latest != verifiedRemote.hash) enqueueRemoteWorkingCopyUpload(database.id)
    }

    private data class KeePassRemoteRebaseResult(
        val writeResult: FileSourceWriteResult,
        val rebasedHash: String
    )

    private suspend fun rebasePendingChangesOntoLatestRemote(
        database: LocalKeePassDatabase,
        boundItemId: String?,
        fileSource: KeePassFileSource,
        syncService: RemoteKeePassSyncService,
        pendingPlan: KeePassPendingFlushPlan,
        originalWorkingHash: String,
        checkRegistration: suspend () -> Unit,
    ): KeePassRemoteRebaseResult? {
        if (!pendingPlan.hasReadyChanges) {
            return null
        }
        KeePassRemoteRebase.requireNoBlockedChanges(pendingPlan)
        val progress = VaultSyncReporter.forTarget(SyncTarget.KeePassDatabase(database.id))
        progress?.report(VaultSyncStep.COMPARE)
        val remoteStat = fileSource.stat()
        val currentRemoteVersion = remoteStat.etag ?: remoteStat.versionToken
        if (currentRemoteVersion.isNullOrBlank()) {
            return null
        }

        syncService.markDownloading(database.id, originalWorkingHash)
        val credentials = loadDatabase(database.id).credentials
        progress?.report(VaultSyncStep.DOWNLOAD)
        val remoteBytes = fileSource.readStable(remoteStat, boundItemId, strings)
        val remoteDatabase = decodeDatabase(
            bytes = remoteBytes,
            credentials = credentials,
            sourceName = "databaseId=${database.id}:pending-rebase"
        )
        progress?.report(VaultSyncStep.MERGE)
        val rebaseResult = KeePassRemoteRebase.applyReadyChanges(remoteDatabase, pendingPlan)
            ?: return null
        val rebasedBytes = encodeDatabase(rebaseResult.updatedDatabase)
        progress?.report(VaultSyncStep.UPLOAD)
        val writeResult = fileSource.writeWithSessionCheck(rebasedBytes, currentRemoteVersion, checkRegistration)
        progress?.report(VaultSyncStep.VERIFY)
        val verifiedRemote = verifyRemoteKdbxWrite(
            database = database,
            fileSource = fileSource,
            credentials = credentials,
            expectedBytes = rebasedBytes,
            sourceLabel = "pending-rebase",
            receipt = writeResult
        )
        checkRegistration()
        updateRemoteSourceBindingIfNeeded(
            database = database,
            writeResult = writeResult
        )

        progress?.report(VaultSyncStep.SAVE)
        database.cacheCopyPath?.let { cachePath ->
            writeInternalRelative(cachePath, verifiedRemote.bytes)
        }
        val latestWorkingHash = readRemoteWorkingCopyBytes(database)
            ?.let { GoogleDriveKeePassSupport.sha256Hex(it) }
        if (latestWorkingHash == null || latestWorkingHash == originalWorkingHash) {
            database.workingCopyPath?.let { workingCopyPath ->
                writeInternalRelative(workingCopyPath, verifiedRemote.bytes)
            }
        }

        return KeePassRemoteRebaseResult(
            writeResult = writeResult,
            rebasedHash = verifiedRemote.hash
        )
    }

    private suspend fun createRemoteFileSource(
        database: LocalKeePassDatabase,
        remoteSource: takagi.ru.monica.data.KeepassRemoteSource
    ): KeePassFileSource = when (database.sourceType) {
        KeePassDatabaseSourceType.REMOTE_WEBDAV -> WebDavKeePassSupport.createFileSource(remoteSource, securityManager, strings = strings)
        KeePassDatabaseSourceType.REMOTE_ONEDRIVE -> OneDriveKeePassSupport.createFileSource(context, remoteSource)
        KeePassDatabaseSourceType.REMOTE_GOOGLE_DRIVE -> GoogleDriveKeePassSupport.createFileSource(context, remoteSource)
        else -> throw IllegalStateException(strings.get(R.string.keepass_error_source_type, database.sourceType))
    }

    private suspend fun updateRemoteSourceBindingIfNeeded(
        database: LocalKeePassDatabase,
        writeResult: FileSourceWriteResult
    ) {
        if (database.sourceType !in setOf(KeePassDatabaseSourceType.REMOTE_ONEDRIVE, KeePassDatabaseSourceType.REMOTE_GOOGLE_DRIVE) ||
            database.sourceId == null) {
            return
        }
        if (writeResult.remoteId.isNullOrBlank() && writeResult.driveId.isNullOrBlank()) {
            return
        }
        val remoteDb = PasswordDatabase.getDatabase(context)
        val remoteSourceDao = remoteDb.keepassRemoteSourceDao()
        val remoteSource = remoteSourceDao.getSourceById(database.sourceId) ?: return
        if (database.sourceType == KeePassDatabaseSourceType.REMOTE_GOOGLE_DRIVE && !remoteSource.itemId.isNullOrBlank()) {
            if (writeResult.remoteId != null && writeResult.remoteId != remoteSource.itemId) {
                throw KeePassSourceChangedException(strings.get(R.string.cloud_message_remote_changed))
            }
            return
        }
        if (!remoteSource.itemId.isNullOrBlank() && !remoteSource.driveId.isNullOrBlank()) {
            return
        }
        remoteSourceDao.updateSource(
            remoteSource.copy(
                itemId = writeResult.remoteId ?: remoteSource.itemId,
                driveId = writeResult.driveId ?: remoteSource.driveId,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    private fun readRemoteWorkingCopyBytes(database: LocalKeePassDatabase): ByteArray? {
        val workingCopyPath = database.workingCopyPath?.takeIf { it.isNotBlank() } ?: return null
        val file = File(context.filesDir, workingCopyPath)
        return if (file.exists()) file.readBytes() else null
    }

    internal suspend fun verifyRemoteKdbxWrite(
        databaseId: Long,
        fileSource: KeePassFileSource,
        expectedBytes: ByteArray,
        sourceLabel: String
    ): RemoteKdbxVerification = withContext(Dispatchers.IO) {
        val database = dao.getDatabaseById(databaseId)
            ?: throw IllegalStateException(strings.get(R.string.keepass_connection_status_missing))
        val credentials = loadDatabase(databaseId).credentials
        verifyRemoteKdbxWrite(
            database = database,
            fileSource = fileSource,
            credentials = credentials,
            expectedBytes = expectedBytes,
            sourceLabel = sourceLabel
        )
    }

    private suspend fun verifyRemoteKdbxWrite(
        database: LocalKeePassDatabase,
        fileSource: KeePassFileSource,
        credentials: Credentials,
        expectedBytes: ByteArray,
        expectedRevision: KeePassSourceRevision = KeePassSourceSafety.revisionOf(expectedBytes),
        sourceLabel: String,
        readBack: ByteArray? = null,
        receipt: FileSourceWriteResult? = null,
        decodedUpload: KeePassDatabase? = null
    ): RemoteKdbxVerification {
        val expectedHash = expectedRevision.sha256
        return try {
            // A Drive receipt binds the encrypted payload to this file and its new version.
            // Reconciliation after a lost response and other providers still verify the actual download.
            val confirmed = fileSource is GoogleDriveKeePassFileSource && receipt != null &&
                fileSource.confirms(receipt, expectedRevision)
            val remoteBytes = if (confirmed) expectedBytes else readBack ?: fileSource.read()
            val remoteRevision = if (confirmed) expectedRevision else KeePassSourceSafety.revisionOf(remoteBytes)
            if (remoteRevision != expectedRevision) {
                throw IOException(
                    strings.get(R.string.keepass_error_upload_verification, remoteBytes.size, expectedBytes.size)
                )
            }
            val decoded = if (confirmed && decodedUpload != null) decodedUpload else decodeDatabase(
                bytes = remoteBytes,
                credentials = credentials,
                sourceName = "databaseId=${database.id}:$sourceLabel"
            )
            Log.i(
                TAG,
                "Remote KDBX write verified db=${database.id} source=${database.sourceType} label=$sourceLabel confirmedByDrive=$confirmed bytes=${remoteBytes.size} hash=${remoteRevision.sha256.take(12)}"
            )
            RemoteKdbxVerification(
                bytes = remoteBytes,
                database = decoded,
                revision = remoteRevision
            )
        } catch (error: Exception) {
            Log.e(
                TAG,
                "Remote KDBX write verification failed db=${database.id} source=${database.sourceType} label=$sourceLabel expectedBytes=${expectedBytes.size} expectedHash=${expectedHash.take(12)}",
                error
            )
            throw error
        }
    }

    private suspend fun getCachedLoadedDatabase(
        databaseId: Long,
        scope: KeePassRecordCountCache.Scope = nativeRecordCountCache.capture(databaseId),
    ): LoadedDatabase? {
        if (!scope.authorized) return null
        if (consumeProcessCacheInvalidation(databaseId)) {
            invalidateLoadedDatabaseCache(databaseId)
            return null
        }

        val now = System.currentTimeMillis()
        val cached = synchronized(loadedDatabaseCache) { loadedDatabaseCache[databaseId] } ?: return null

        val latestDatabase = runCatching { dao.getDatabaseById(databaseId) }.getOrNull() ?: return null
        if (!sameNativeSourceConfiguration(latestDatabase, cached.loaded.database)) {
            invalidateLoadedDatabaseCache(databaseId)
            return null
        }

        // Internal storage: keep cache warm as long as underlying file signature is unchanged.
        val cachedSignature = cached.loaded.sourceSignature
        if (cachedSignature != null) {
            val currentSignature = currentSourceSignature(latestDatabase)
            if (currentSignature == null || currentSignature != cachedSignature) {
                invalidateLoadedDatabaseCache(databaseId)
                return null
            }
        } else if (now - cached.cachedAtMs > UNKNOWN_SOURCE_CACHE_TTL_MS) {
            // External URI source does not have cheap signature checks, so keep a bounded cache window.
            invalidateLoadedDatabaseCache(databaseId)
            return null
        }

        // The DAO lookup suspends. A lock, rebind or newer write can retire this entry.
        synchronized(loadedDatabaseCache) {
            check(nativeRecordCountCache.capture(databaseId) == scope) { "KeePass session changed during read" }
            if (loadedDatabaseCache[databaseId] !== cached) return null
        }
        return cached.loaded.copy(database = latestDatabase)
    }

    private fun currentSourceSignature(database: LocalKeePassDatabase): DatabaseSourceSignature? {
        if (database.resolvedActiveStorageLocation() != KeePassStorageLocation.INTERNAL) return null
        val file = File(context.filesDir, database.resolvedActiveFilePath())
        if (!file.exists()) return null
        return DatabaseSourceSignature(
            sizeBytes = file.length(),
            lastModifiedEpochMs = file.lastModified()
        )
    }

    private fun publishRecordCount(loaded: LoadedDatabase, scope: KeePassRecordCountCache.Scope) {
        nativeRecordCountCache.publish(scope, activeRecordCount(loaded.keePassDatabase), loaded.sourceRevision,
            registrationDigest(loaded.database))
    }

    private fun activeRecordCount(database: KeePassDatabase): Long {
        // Count group membership only; do not resolve/decrypt fields, history or attachments.
        val recycleBin = database.content.meta.recycleBinUuid?.takeUnless { it == UUID(0, 0) }
        val pending = ArrayDeque<Group>()
        pending.add(database.content.group)
        var count = 0L
        while (pending.isNotEmpty()) {
            val group = pending.removeLast()
            if (group.uuid == recycleBin) continue
            count += group.entries.size.toLong()
            pending.addAll(group.groups)
        }
        return count
    }

    private fun cacheLoadedDatabase(loaded: LoadedDatabase, recordCountScope: KeePassRecordCountCache.Scope) {
        synchronized(loadedDatabaseCache) {
            if (!recordCountScope.authorized || nativeRecordCountCache.capture(loaded.database.id) != recordCountScope) return
            loadedDatabaseCache[loaded.database.id] = CachedLoadedDatabase(
                loaded = loaded,
                cachedAtMs = System.currentTimeMillis()
            )
            publishRecordCount(loaded, recordCountScope)
            notifyNativeIconsChanged(loaded.database.id)
            trimLoadedDatabaseCacheLocked()
        }
    }

    private fun invalidateLoadedDatabaseCache(databaseId: Long) {
        synchronized(loadedDatabaseCache) {
            loadedDatabaseCache.remove(databaseId)
            nativeRecordCountCache.invalidate(databaseId)
            notifyNativeIconsChanged(databaseId)
        }
        nativeSessionCache.invalidate(databaseId)
        nativeProjectionBundleCache.invalidate(databaseId)
    }

    private fun encodeDatabase(
        keePassDatabase: KeePassDatabase,
        estimatedSizeBytes: Long? = null
    ): ByteArray {
        return ByteArrayOutputStream(
            KeePassEncodeBufferPolicy.initialCapacity(estimatedSizeBytes)
        ).use { output ->
            KeePassCodecSupport.encode(keePassDatabase, output)
            output.toByteArray()
        }
    }

    private fun encodeDatabaseArtifact(keePassDatabase: KeePassDatabase): EncodedDatabaseArtifact {
        val file = File.createTempFile("keepass-encoded-", ".kdbx", context.cacheDir)
        try {
            val revision = encodeKeePassDatabaseArtifactFile(keePassDatabase, file)
            return EncodedDatabaseArtifact(file, revision)
        } catch (error: Throwable) {
            file.delete()
            throw error
        }
    }

    private fun writeInternal(database: LocalKeePassDatabase, encodedFile: File, checkBeforeCommit: (() -> Unit)? = null) {
        try {
            val file = File(context.filesDir, database.resolvedActiveFilePath())
            writeInternalFile(file, encodedFile, checkBeforeCommit)
        } catch (t: Throwable) {
            throw normalizeError(t)
        }
    }

    private fun writeInternal(database: LocalKeePassDatabase, bytes: ByteArray) {
        try {
            val file = File(context.filesDir, database.resolvedActiveFilePath())
            writeInternalFile(file, bytes)
        } catch (t: Throwable) {
            throw normalizeError(t)
        }
    }

    private fun writeInternalRelative(relativePath: String, bytes: ByteArray) {
        try {
            val file = File(context.filesDir, relativePath)
            writeInternalFile(file, bytes)
        } catch (t: Throwable) {
            throw normalizeError(t)
        }
    }

    private fun writeInternalFile(file: File, bytes: ByteArray) = replaceInternalFile(file) { it.write(bytes) }

    private fun writeInternalFile(file: File, encodedFile: File, checkBeforeCommit: (() -> Unit)?) =
        replaceInternalFile(file, checkBeforeCommit) { output ->
            encodedFile.inputStream().use { input -> input.copyTo(output) }
        }

    private fun replaceInternalFile(
        file: File,
        checkBeforeCommit: (() -> Unit)? = null,
        write: (FileOutputStream) -> Unit,
    ) {
        val parent = file.parentFile ?: throw IOException(strings.get(R.string.storage_error_invalid_path))
        if (!parent.isDirectory && !parent.mkdirs()) throw IOException(strings.get(R.string.storage_error_create_directory))
        val tempFile = File.createTempFile("kdbx-", ".tmp", parent)
        try {
            FileOutputStream(tempFile).use {
                write(it)
                it.flush()
                it.fd.sync()
            }
            checkBeforeCommit?.invoke()
            // Android rename replaces the destination atomically on the same filesystem.
            // A failed rename must never fall back to truncating the last good copy.
            if (!tempFile.renameTo(file)) throw IOException(strings.get(R.string.keepass_operation_remote_sync_failed))
        } finally {
            tempFile.delete()
        }
    }

    private fun writeExternal(
        database: LocalKeePassDatabase,
        bytes: ByteArray,
        targetRevision: KeePassSourceRevision,
        expectedSourceRevision: KeePassSourceRevision?,
    ) {
        val temporary = File.createTempFile("keepass-raw-write-", ".kdbx", context.cacheDir)
        try {
            FileOutputStream(temporary).use { output ->
                output.write(bytes)
                output.flush()
                output.fd.sync()
            }
            writeExternal(database, temporary, targetRevision, expectedSourceRevision)
        } finally {
            temporary.delete()
        }
    }

    private fun writeExternal(
        database: LocalKeePassDatabase,
        encodedFile: File,
        targetRevision: KeePassSourceRevision,
        expectedSourceRevision: KeePassSourceRevision?,
        checkBeforeCommit: (() -> Unit)? = null,
        preflightSource: Boolean = true,
    ) {
        val uri = Uri.parse(database.resolvedActiveFilePath())
        // The verified recovery copy hashes the live document immediately before replacement.
        // A separate preflight is needed for strict writes or when there is no known revision.
        val originalRevision = if (preflightSource || expectedSourceRevision == null) {
            val current = openExternalInputStream(uri)?.use(KeePassSourceSafety::revisionOf)
                ?: throw IOException(strings.get(R.string.storage_error_read_database))
            if (expectedSourceRevision != null) {
                KeePassSourceSafety.requireUnchanged(expectedSourceRevision, current, uri.toString(), strings)
            }
            current
        } else {
            expectedSourceRevision
        }
        val recoveryCopy = openExternalInputStream(uri)?.use { input ->
            recoveryStore.create(database.id, input) { revision ->
                KeePassSourceSafety.requireUnchanged(originalRevision, revision, uri.toString(), strings)
            }
        } ?: throw IOException(strings.get(R.string.storage_error_recovery_copy))

        encodedFile.inputStream().use { input ->
            checkBeforeCommit?.invoke()
            val output = openExternalOutputStream(uri) {
                // A rejected open can block while another client saves or the session locks.
                val current = openExternalInputStream(uri)?.use(KeePassSourceSafety::revisionOf)
                    ?: throw IOException(strings.get(R.string.storage_error_read_database))
                KeePassSourceSafety.requireUnchanged(originalRevision, current, uri.toString(), strings)
                checkBeforeCommit?.invoke()
            } ?: throw IOException(strings.get(R.string.storage_error_write_database))
            try {
                output.use {
                    input.copyTo(it)
                    it.flush()
                }
            } catch (error: IOException) {
                restoreInterruptedWrite(uri, encodedFile, recoveryCopy, checkBeforeCommit)
                throw normalizeError(error)
            }
        }

        val writtenRevision = openExternalInputStream(uri)?.use(KeePassSourceSafety::revisionOf)
            ?: throw IOException(strings.get(R.string.storage_error_verify_database))
        if (writtenRevision != targetRevision) {
            throw IOException(strings.get(R.string.storage_error_write_verification))
        }
        if (!recoveryStore.deleteVerified(recoveryCopy)) {
            Log.w(TAG, "Verified KeePass recovery copy could not be removed: ${recoveryCopy.file}")
        }
        recoveryStore.prune(database.id)
    }

    private fun restoreInterruptedWrite(
        uri: Uri,
        encodedFile: File,
        recoveryCopy: KeePassRecoveryCopy,
        checkBeforeCommit: (() -> Unit)?,
    ) {
        // A failed close may still have committed the whole file. Preserve complete,
        // unreadable or unrelated contents and leave the verified copy for recovery.
        fun checkInterrupted() {
            check(openExternalInputStream(uri)?.use { KeePassSourceSafety.isIncompleteWrite(it, encodedFile) } == true)
            checkBeforeCommit?.invoke()
        }
        try {
            check(recoveryStore.verify(recoveryCopy))
            recoveryCopy.file.inputStream().use { input ->
                checkInterrupted()
                writeUriCopyVerified(uri, input, recoveryCopy.revision, ::checkInterrupted)
            }
            recoveryStore.deleteVerified(recoveryCopy)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w(TAG, "External KeePass recovery copy retained after write failure", error)
        }
    }

    private fun writeExternalBytes(uri: Uri, bytes: ByteArray) {
        openExternalOutputStream(uri)?.use { output ->
            output.write(bytes)
            output.flush()
        } ?: throw IOException(strings.get(R.string.storage_error_write_database))
    }

    private fun openExternalOutputStream(uri: Uri, beforeRetry: () -> Unit = {}): OutputStream? =
        try {
            context.contentResolver.openOutputStream(uri, "wt")
        } catch (e: Exception) {
            if (e !is FileNotFoundException && e !is UnsupportedOperationException && e !is IllegalArgumentException) throw e
            beforeRetry()
            context.contentResolver.openOutputStream(uri, "rwt")
        }

    internal suspend fun inspectCurrentRemoteConflict(
        databaseId: Long
    ): Result<KeePassRemoteConflictPreview> = withContext(Dispatchers.IO) {
        val scope = nativeRecordCountCache.capture(databaseId)
        withDatabaseMutationLocks(listOf(databaseId)) { inspectCurrentRemoteConflictLocked(databaseId, scope) }
    }

    private suspend fun inspectCurrentRemoteConflictLocked(
        databaseId: Long,
        scope: KeePassRecordCountCache.Scope,
    ): Result<KeePassRemoteConflictPreview> {
        return try {
            val context = loadCurrentRemoteConflictContext(databaseId, scope)
            checkSyncRegistration(scope, context.database)
            Result.success(
                KeePassRemoteConflictPreview(
                    snapshot = KeePassConflictCenter.inspect(
                        context.baseDatabase,
                        context.localDatabase,
                        context.remoteDatabase
                    ),
                    localRevision = KeePassSourceSafety.revisionOf(context.localBytes),
                    remoteRevision = KeePassSourceSafety.revisionOf(context.remoteBytes),
                    baseRevision = KeePassSourceSafety.revisionOf(context.baseBytes),
                    remoteVersionToken = context.remoteStat.etag ?: context.remoteStat.versionToken,
                    remoteSizeBytes = context.remoteBytes.size.toLong()
                )
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(normalizeError(error))
        }
    }

    internal suspend fun resolveCurrentRemoteConflict(
        databaseId: Long,
        decision: KeePassConflictDecision,
        expectedLocalRevision: String,
        expectedRemoteRevision: String,
        selections: Map<String, KeePassConflictResolutionSide> = emptyMap()
    ): Result<KeePassRemoteConflictResolution> = withContext(Dispatchers.IO) {
        val scope = nativeRecordCountCache.capture(databaseId)
        withDatabaseMutationLocks(listOf(databaseId)) {
            resolveCurrentRemoteConflictLocked(
                databaseId, decision, expectedLocalRevision, expectedRemoteRevision, selections, scope
            )
        }
    }

    private suspend fun resolveCurrentRemoteConflictLocked(
        databaseId: Long,
        decision: KeePassConflictDecision,
        expectedLocalRevision: String,
        expectedRemoteRevision: String,
        selections: Map<String, KeePassConflictResolutionSide>,
        scope: KeePassRecordCountCache.Scope,
    ): Result<KeePassRemoteConflictResolution> {
        return try {
            val context = loadCurrentRemoteConflictContext(databaseId, scope)
            val localRevision = KeePassSourceSafety.revisionOf(context.localBytes)
            val remoteRevision = KeePassSourceSafety.revisionOf(context.remoteBytes)
            require(localRevision.sha256 == expectedLocalRevision) {
                "The local KeePass database changed after conflict review; reopen the conflict center"
            }
            require(remoteRevision.sha256 == expectedRemoteRevision) {
                "The remote KeePass database changed after conflict review; reopen the conflict center"
            }
            val resolved = if (decision == KeePassConflictDecision.MERGE) {
                KeePassConflictCenter.resolveSelected(
                    baseDatabase = context.baseDatabase,
                    localDatabase = context.localDatabase,
                    remoteDatabase = context.remoteDatabase,
                    selections = selections
                )
            } else {
                KeePassConflictCenter.resolve(
                    baseDatabase = context.baseDatabase,
                    localDatabase = context.localDatabase,
                    remoteDatabase = context.remoteDatabase,
                    decision = decision
                )
            }
            if (resolved.cancelled || resolved.database == null) {
                return Result.success(
                    KeePassRemoteConflictResolution(
                        decision = decision,
                        conflictCopyCount = 0,
                        finalRevision = null,
                        cancelled = true,
                        retainedRecoveryCopies = 0
                    )
                )
            }

            accessPolicy.requireWritable(databaseId)
            val pendingRepository = keePassPendingChangeRepository()
            val reviewedChangeIds = pendingRepository.getUnfinishedChangesByDatabase(databaseId).map { it.id }
            val finalDatabase = resolved.database
            val finalBytes = encodeDatabase(finalDatabase)
            requirePreflightAllowed(
                KeePassWritePreflight.evaluateRuntime(
                    currentDatabaseBytes = maxOf(context.localBytes.size, context.remoteBytes.size).toLong(),
                    incomingPayloadBytes = finalBytes.size.toLong()
                )
            )
            decodeDatabase(finalBytes, context.credentials, sourceName = "conflict-resolution-preview")
            val retainedCopies = listOf(context.localBytes, context.remoteBytes)
                .distinctBy { bytes -> KeePassSourceSafety.revisionOf(bytes).sha256 }
                .map { bytes -> recoveryStore.create(databaseId, bytes) }

            val remoteDb = PasswordDatabase.getDatabase(this@KeePassKdbxService.context)
            val syncService = RemoteKeePassSyncService(
                databaseDao = dao,
                remoteSourceDao = remoteDb.keepassRemoteSourceDao(),
                syncStateDao = remoteDb.keepassRemoteSyncStateDao(),
                strings = strings,
            )
            checkSyncRegistration(scope, context.database)
            val finalWriteResult = if (decision == KeePassConflictDecision.USE_REMOTE) {
                FileSourceWriteResult(
                    versionToken = context.remoteStat.versionToken,
                    etag = context.remoteStat.etag,
                    lastModified = context.remoteStat.lastModified,
                    remoteId = context.remoteStat.remoteId,
                    driveId = context.remoteStat.driveId
                )
            } else {
                val version = requireNotNull(context.remoteStat.etag ?: context.remoteStat.versionToken) {
                    "Remote version information is unavailable; refresh the comparison before writing"
                }
                context.fileSource.writeWithSessionCheck(finalBytes, version) {
                    checkSyncRegistration(scope, context.database)
                }
            }
            val verifiedBytes = if (decision == KeePassConflictDecision.USE_REMOTE) {
                context.remoteBytes
            } else {
                verifyRemoteKdbxWrite(
                    database = context.database,
                    fileSource = context.fileSource,
                    credentials = context.credentials,
                    expectedBytes = finalBytes,
                    sourceLabel = "conflict-center",
                    receipt = finalWriteResult
                ).bytes
            }
            val verifiedDatabase = if (decision == KeePassConflictDecision.USE_REMOTE) {
                context.remoteDatabase
            } else {
                decodeDatabase(verifiedBytes, context.credentials, sourceName = "conflict-center-verified")
            }
            val finalRevision = KeePassSourceSafety.revisionOf(verifiedBytes)
            withContext(NonCancellable) {
                checkSyncRegistration(scope, context.database)
                writeInternalRelative(requireNotNull(context.database.workingCopyPath), verifiedBytes)
                writeInternalRelative(requireNotNull(context.database.cacheCopyPath), verifiedBytes)
                remoteDb.withTransaction {
                    updateRemoteSourceBindingIfNeeded(context.database, finalWriteResult)
                    val latestRegistration = requireNotNull(dao.getDatabaseById(databaseId))
                    // Metadata writes copy the registration, so do this before marking it in sync.
                    updateStoredDatabaseMetadata(latestRegistration, verifiedDatabase)
                    syncService.markSynchronized(
                        databaseId = databaseId,
                        versionToken = finalWriteResult.versionToken,
                        etag = finalWriteResult.etag,
                        baseHash = finalRevision.sha256,
                        workingHash = finalRevision.sha256
                    )
                    pendingRepository.settleConflictChanges(
                        databaseId = databaseId,
                        changeIds = reviewedChangeIds,
                        discardLocalChanges = decision == KeePassConflictDecision.USE_REMOTE
                    )
                }
                invalidateProcessCache(databaseId)
            }
            recoveryStore.prune(databaseId, keepNewest = 6)
            Result.success(
                KeePassRemoteConflictResolution(
                    decision = decision,
                    conflictCopyCount = resolved.conflictCopyCount,
                    finalRevision = finalRevision,
                    cancelled = false,
                    retainedRecoveryCopies = retainedCopies.size
                )
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(normalizeError(error))
        }
    }

    private suspend fun loadCurrentRemoteConflictContext(
        databaseId: Long,
        scope: KeePassRecordCountCache.Scope,
    ): CurrentRemoteConflictContext {
        checkSyncSession(scope)
        val database = dao.getDatabaseById(databaseId)
            ?: throw IllegalArgumentException("KeePass database not found: $databaseId")
        require(database.isRemoteSource() && database.sourceId != null) {
            "The selected KeePass database is not a remote database"
        }
        val remoteDb = PasswordDatabase.getDatabase(context)
        val remoteSource = remoteDb.keepassRemoteSourceDao().getSourceById(database.sourceId)
            ?: throw IllegalStateException("KeePass remote source not found")
        val fileSource = createRemoteFileSource(database, remoteSource)
        val remoteStat = fileSource.stat()
        val remoteBytes = fileSource.readStable(remoteStat, remoteSource.itemId, strings)
        checkSyncRegistration(scope, database)
        val loaded = loadDatabase(databaseId)
        val localBytes = readDatabaseSnapshot(database).bytes
        val cachePath = database.cacheCopyPath
            ?: throw IllegalStateException("KeePass conflict base copy is unavailable")
        val cacheFile = File(context.filesDir, cachePath)
        if (!cacheFile.isFile) throw IllegalStateException("KeePass conflict base copy is unavailable")
        val baseBytes = cacheFile.readBytes()
        return CurrentRemoteConflictContext(
            database = database,
            credentials = loaded.credentials,
            localDatabase = loaded.keePassDatabase,
            localBytes = localBytes,
            baseDatabase = decodeDatabase(
                baseBytes,
                loaded.credentials,
                sourceName = "databaseId=$databaseId:conflict-base",
                logFailure = false
            ),
            baseBytes = baseBytes,
            remoteDatabase = decodeDatabase(
                remoteBytes,
                loaded.credentials,
                sourceName = "databaseId=$databaseId:conflict-remote"
            ),
            remoteBytes = remoteBytes,
            remoteStat = remoteStat,
            fileSource = fileSource
        )
    }

    private suspend fun writeRawDatabaseBytes(
        database: LocalKeePassDatabase,
        credentials: Credentials,
        keePassDatabase: KeePassDatabase,
        bytes: ByteArray,
        expectedSourceRevision: KeePassSourceRevision?
    ) {
        val recordCountScope = nativeRecordCountCache.capture(database.id)
        accessPolicy.requireWritable(database.id)
        val sourceRevision = KeePassSourceSafety.revisionOf(bytes)
        decodeDatabase(bytes, credentials, sourceName = "databaseId=${database.id}:raw-write-verify")
        if (database.resolvedActiveStorageLocation() == KeePassStorageLocation.INTERNAL) {
            writeInternal(database, bytes)
        } else {
            writeExternal(
                database = database,
                bytes = bytes,
                targetRevision = sourceRevision,
                expectedSourceRevision = expectedSourceRevision
            )
        }
        var resolvedDatabase = keePassDatabase
        var persistedRevision = sourceRevision
        var sourceEtag: String? = null
        var sourceLastModified: String? = null
        if (database.isRemoteSource()) {
            val outcome = syncRemoteWorkingCopy(
                scope = recordCountScope,
                database = database,
                credentials = credentials,
                bytes = bytes,
                sourceRevision = sourceRevision
            )
            if (outcome != null) {
                resolvedDatabase = outcome.finalDatabase
                persistedRevision = outcome.finalRevision
                sourceEtag = outcome.writeResult.etag
                sourceLastModified = outcome.writeResult.lastModified?.toString()
            }
        }
        cachePersistedDatabase(
            database = database,
            credentials = credentials,
            keePassDatabase = resolvedDatabase,
            sourceRevision = persistedRevision,
            sourceEtag = sourceEtag,
            sourceLastModified = sourceLastModified,
            recordCountScope = recordCountScope,
        )
        updateStoredDatabaseMetadata(database, resolvedDatabase)
    }

    /** Restores a verified raw KDBX file without first materialising it as a ByteArray. */
    private suspend fun writeRawDatabaseFile(
        database: LocalKeePassDatabase,
        credentials: Credentials,
        keePassDatabase: KeePassDatabase,
        file: File,
        sourceRevision: KeePassSourceRevision,
        expectedSourceRevision: KeePassSourceRevision?,
    ) {
        val recordCountScope = nativeRecordCountCache.capture(database.id)
        accessPolicy.requireWritable(database.id)
        require(KeePassSourceSafety.revisionOf(file) == sourceRevision) {
            "KeePass recovery source changed before restore"
        }
        if (database.resolvedActiveStorageLocation() == KeePassStorageLocation.INTERNAL) {
            writeInternal(database, file)
        } else {
            writeExternal(
                database = database,
                encodedFile = file,
                targetRevision = sourceRevision,
                expectedSourceRevision = expectedSourceRevision,
            )
        }
        var sourceEtag: String? = null
        var sourceLastModified: String? = null
        if (database.isRemoteSource()) {
            // Existing remote source APIs still accept byte arrays. Keep that allocation
            // at the actual network boundary while local restore remains fully streamed.
            val outcome = syncRemoteWorkingCopy(
                scope = recordCountScope,
                database = database,
                credentials = credentials,
                bytes = file.readBytes(),
                sourceRevision = sourceRevision,
            )
            if (outcome != null) {
                sourceEtag = outcome.writeResult.etag
                sourceLastModified = outcome.writeResult.lastModified?.toString()
            }
        }
        cachePersistedDatabase(
            database = database,
            credentials = credentials,
            keePassDatabase = keePassDatabase,
            sourceRevision = sourceRevision,
            sourceEtag = sourceEtag,
            sourceLastModified = sourceLastModified,
            recordCountScope = recordCountScope,
        )
        updateStoredDatabaseMetadata(database, keePassDatabase)
    }

    private fun writeUriCopyVerified(uri: Uri, bytes: ByteArray) {
        openExternalOutputStream(uri)?.use { output ->
            output.write(bytes)
            output.flush()
        } ?: throw IOException("Unable to write the KeePass destination")
        val written = readBytesFromUri(uri, "Unable to verify the KeePass destination")
        if (KeePassSourceSafety.revisionOf(written) != KeePassSourceSafety.revisionOf(bytes)) {
            throw IOException("KeePass destination verification failed")
        }
    }

    private fun writeUriCopyVerified(
        uri: Uri,
        input: InputStream,
        expectedRevision: KeePassSourceRevision,
        beforeRetry: () -> Unit = {},
    ) {
        openExternalOutputStream(uri, beforeRetry)?.use { output ->
            val copiedRevision = KeePassSourceSafety.copyAndRevision(input, output)
            output.flush()
            if (copiedRevision != expectedRevision) {
                throw IOException("KeePass source changed while copying")
            }
        } ?: throw IOException("Unable to write the KeePass destination")
        val writtenRevision = openExternalInputStream(uri)?.use(KeePassSourceSafety::revisionOf)
            ?: throw IOException("Unable to verify the KeePass destination")
        if (writtenRevision != expectedRevision) {
            throw IOException("KeePass destination verification failed")
        }
    }

    private fun requirePreflightAllowed(result: KeePassWritePreflightResult) {
        if (result.allowed) return
        val requiredMiB = (result.additionalBytesRequired + MIB_BYTES - 1L) / MIB_BYTES
        throw IOException(
            "Insufficient memory for this KeePass operation; approximately $requiredMiB MiB more is required"
        )
    }

    suspend fun resolveRemoteConflict(
        databaseId: Long,
        remoteBytes: ByteArray
    ): Result<KeePassConflictResolutionResult> = withContext(Dispatchers.IO) {
        try {
            val loaded = loadDatabase(databaseId)
            val resolved = resolveRemoteConflictInternal(
                database = loaded.database,
                credentials = loaded.credentials,
                localDatabase = loaded.keePassDatabase,
                remoteBytes = remoteBytes
            )
            Result.success(
                KeePassConflictResolutionResult(
                    mergedBytes = resolved.mergedBytes,
                    conflictCopyCount = resolved.conflictCopyCount
                )
            )
        } catch (error: Exception) {
            Result.failure(normalizeError(error))
        }
    }

    private fun isRemoteVersionConflict(error: Throwable): Boolean {
        return error.hasKeePassSourceChangedCause() ||
            error.message?.contains("远端文件已变化", ignoreCase = true) == true ||
            error.message?.contains(strings.get(R.string.keepass_sync_remote_changed), ignoreCase = true) == true ||
            error.message?.contains("remote file changed", ignoreCase = true) == true ||
            error.message?.contains("version conflict", ignoreCase = true) == true
    }

    private suspend fun resolveRemoteConflictInternal(
        database: LocalKeePassDatabase,
        credentials: Credentials,
        localDatabase: KeePassDatabase,
        remoteBytes: ByteArray
    ): InternalConflictResolutionResult {
        val cachePath = database.cacheCopyPath
            ?: throw IllegalStateException(strings.get(R.string.keepass_error_conflict_cache_missing))
        val cacheFile = File(context.filesDir, cachePath)
        if (!cacheFile.exists()) {
            throw IllegalStateException(strings.get(R.string.keepass_error_conflict_cache_missing))
        }

        val remoteDatabase = decodeDatabase(
            bytes = remoteBytes,
            credentials = credentials,
            sourceName = "databaseId=${database.id}:remote-conflict"
        )
        val baseDatabase = decodeDatabase(
            bytes = cacheFile.readBytes(),
            credentials = credentials,
            sourceName = "databaseId=${database.id}:base-conflict",
            logFailure = false
        )
        val mergedResult = KeePassConflictCenter.resolve(
            baseDatabase = baseDatabase,
            localDatabase = localDatabase,
            remoteDatabase = remoteDatabase,
            decision = KeePassConflictDecision.MERGE
        )
        val mergedDatabase = mergedResult.database
            ?: throw IllegalStateException("KeePass conflict merge was cancelled")
        return InternalConflictResolutionResult(
            mergedDatabase = mergedDatabase,
            mergedBytes = encodeDatabase(mergedDatabase),
            conflictCopyCount = mergedResult.conflictCopyCount
        )
    }

    private fun mergeDatabasesForConflictResolution(
        baseDatabase: KeePassDatabase,
        localDatabase: KeePassDatabase,
        remoteDatabase: KeePassDatabase
    ): Pair<KeePassDatabase, Int> {
        val baseEntries = buildConflictEntrySnapshotMap(baseDatabase)
        val localEntries = buildConflictEntrySnapshotMap(localDatabase)
        val remoteEntries = buildConflictEntrySnapshotMap(remoteDatabase)

        var mergedRoot = remoteDatabase.content.group
        var conflictCopyCount = 0

        val candidateUuids = (baseEntries.keys + localEntries.keys).toSet()
        candidateUuids.forEach { uuid ->
            val baseSnapshot = baseEntries[uuid]
            val localSnapshot = localEntries[uuid]
            val remoteSnapshot = remoteEntries[uuid]

            val localChanged = hasConflictSnapshotChanged(baseSnapshot, localSnapshot)
            if (!localChanged) {
                return@forEach
            }

            val remoteChanged = hasConflictSnapshotChanged(baseSnapshot, remoteSnapshot)
            if (localSnapshot == null) {
                if (!remoteChanged) {
                    mergedRoot = treeEditor.removeEntryInGroup(mergedRoot) { it.uuid == uuid }.first
                }
                return@forEach
            }

            if (remoteChanged && remoteSnapshot != null && hasConflictSnapshotChanged(localSnapshot, remoteSnapshot)) {
                val conflictCopy = buildRemoteConflictCopy(remoteSnapshot.entry)
                if (!containsConflictCopyInGroupPath(
                        rootGroup = mergedRoot,
                        groupPath = remoteSnapshot.groupPath,
                        candidate = conflictCopy
                    )
                ) {
                    mergedRoot = treeEditor.addEntryToGroupPath(
                        rootGroup = mergedRoot,
                        groupPath = remoteSnapshot.groupPath,
                        entry = conflictCopy
                    )
                    conflictCopyCount++
                }
            }

            val withoutExisting = treeEditor.removeEntryInGroup(mergedRoot) { it.uuid == uuid }.first
            mergedRoot = treeEditor.addEntryToGroupPath(
                rootGroup = withoutExisting,
                groupPath = localSnapshot.groupPath,
                entry = localSnapshot.entry
            )
        }

        return remoteDatabase.modifyParentGroup { mergedRoot } to conflictCopyCount
    }

    private fun buildConflictEntrySnapshotMap(
        keePassDatabase: KeePassDatabase
    ): Map<UUID, RemoteConflictEntrySnapshot> {
        return collectEntryContexts(keePassDatabase)
            .first
            .associate { context ->
                context.entry.uuid to RemoteConflictEntrySnapshot(
                    entry = context.entry,
                    groupPath = context.groupPath,
                    signature = buildConflictEntrySignature(context.entry)
                )
            }
    }

    private fun hasConflictSnapshotChanged(
        base: RemoteConflictEntrySnapshot?,
        candidate: RemoteConflictEntrySnapshot?
    ): Boolean {
        return when {
            base == null -> candidate != null
            candidate == null -> true
            else -> base.groupPath != candidate.groupPath || base.signature != candidate.signature
        }
    }

    private fun buildRemoteConflictCopy(entry: Entry): Entry {
        val currentTitle = getFieldValue(entry, "Title").ifBlank { "Untitled" }
        val normalizedConflictTitle = normalizeRemoteConflictTitle(currentTitle)
        var hasConflictMarker = false
        val updatedFields = entry.fields
            .mapNotNull { (key, value) ->
                if (key == FIELD_MONICA_LOCAL_ID || key == FIELD_MONICA_ITEM_ID) {
                    return@mapNotNull null
                }
                if (key == FIELD_MONICA_CONFLICT_COPY) {
                    hasConflictMarker = true
                    return@mapNotNull key to EntryValue.Plain("true")
                }
                if (key == "Title") {
                    key to EntryValue.Plain(normalizedConflictTitle)
                } else {
                    key to value
                }
            }
            .toMutableList()
        if (updatedFields.none { it.first == "Title" }) {
            updatedFields += "Title" to EntryValue.Plain(normalizedConflictTitle)
        }
        if (!hasConflictMarker) {
            updatedFields += FIELD_MONICA_CONFLICT_COPY to EntryValue.Plain("true")
        }
        return entry.copy(
            uuid = UUID.randomUUID(),
            fields = EntryFields.of(*updatedFields.toTypedArray())
        )
    }

    private fun containsConflictCopyInGroupPath(
        rootGroup: Group,
        groupPath: String?,
        candidate: Entry
    ): Boolean {
        val targetSignature = buildConflictEntrySignature(candidate)
        return collectEntriesInGroupPath(rootGroup, groupPath)
            .any { existing -> buildConflictEntrySignature(existing) == targetSignature }
    }

    private fun buildConflictEntrySignature(entry: Entry): String {
        return KeePassEntryFingerprint.build(entry)
    }

    private fun normalizeRemoteConflictTitle(title: String): String {
        val normalized = normalizeRemoteConflictTitleForSignature(title)
        val hasSuffix = normalized.endsWith(" $REMOTE_CONFLICT_TITLE_SUFFIX") ||
            normalized == REMOTE_CONFLICT_TITLE_SUFFIX
        if (hasSuffix) {
            return normalized
        }
        val baseTitle = normalized.ifBlank { "Untitled" }
        return "$baseTitle $REMOTE_CONFLICT_TITLE_SUFFIX"
    }

    private fun normalizeRemoteConflictTitleForSignature(title: String): String {
        val suffixPattern = Regex("\\s*\\Q$REMOTE_CONFLICT_TITLE_SUFFIX\\E(?:\\s*\\Q$REMOTE_CONFLICT_TITLE_SUFFIX\\E)*\\s*$")
        val baseTitle = title
            .replace(suffixPattern, "")
            .trim()
        val hadSuffix = suffixPattern.containsMatchIn(title)
        return if (hadSuffix) {
            val normalizedBase = baseTitle.ifBlank { "Untitled" }
            "$normalizedBase $REMOTE_CONFLICT_TITLE_SUFFIX"
        } else {
            baseTitle
        }
    }

    private fun normalizeError(throwable: Throwable): Throwable {
        if (throwable is KeePassOperationException || throwable is IllegalArgumentException) {
            return throwable
        }
        return throwable.toKeePassOperationException(strings)
    }

    private fun logMutationFailure(
        operation: String,
        databaseId: Long,
        error: Throwable,
    ): Throwable {
        val normalized = normalizeError(error)
        val root = normalized.rootCause()
        val code = (normalized as? KeePassOperationException)?.code
            ?: KeePassErrorCode.IO_READ_WRITE_FAILED
        Log.e(
            TAG,
            "$operation failed db=$databaseId code=$code root=${root.javaClass.name}: ${root.message.orEmpty()}",
            normalized,
        )
        return normalized
    }
}
