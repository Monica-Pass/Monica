package takagi.ru.monica.repository
import kotlinx.serialization.json.*

import takagi.ru.monica.data.ApiTokenPayload
import takagi.ru.monica.data.ApiTokenMetadata
import takagi.ru.monica.data.NativeApiToken
import takagi.ru.monica.data.NativeApiTokenSummary
import takagi.ru.monica.data.NativeApiTokenAttachment
import takagi.ru.monica.data.NativeApiTokenUpload
import takagi.ru.monica.data.NativeApiTokenAssets
import takagi.ru.monica.data.model.EmbeddedWalletContent
import android.content.Context
import takagi.ru.monica.R
import takagi.ru.monica.utils.AppLocaleStringResolver
import android.net.Uri
import android.util.Base64
import java.io.File
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import uniffi.mdbx_ffi.MdbxAttachmentBatchCommand
import kotlinx.coroutines.withContext
import okio.utf8Size
import org.json.JSONArray
import org.json.JSONObject
import takagi.ru.monica.attachments.model.Attachment
import takagi.ru.monica.attachments.storage.AttachmentKeyVault
import takagi.ru.monica.attachments.storage.AttachmentStorage
import takagi.ru.monica.data.CustomFieldDao
import takagi.ru.monica.data.CustomFieldDraft
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.LocalMdbxDatabase
import takagi.ru.monica.data.LocalMdbxDatabaseDao
import takagi.ru.monica.data.MdbxTigaMode
import takagi.ru.monica.data.MdbxSyncStatus
import takagi.ru.monica.data.MdbxSyncStateSnapshot
import takagi.ru.monica.data.MdbxSyncStateStore
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.capabilities
import takagi.ru.monica.data.supports
import takagi.ru.monica.data.isRemoteSource
import takagi.ru.monica.data.PasskeyEntry
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.PasswordEntryDao
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.data.SecureItemDao
import takagi.ru.monica.data.resolvedActiveFilePath
import takagi.ru.monica.passkey.PasskeyPrivateKeyStore
import takagi.ru.monica.passkey.PasskeyPrivateKeySupport
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.util.TotpDataResolver
import uniffi.mdbx_ffi.MdbxAttachmentContentLimits
import uniffi.mdbx_ffi.MdbxAttachmentCreateRequest
import uniffi.mdbx_ffi.MdbxConflictChoice
import uniffi.mdbx_ffi.MdbxDeviceAssurance
import uniffi.mdbx_ffi.MdbxDeviceContext
import uniffi.mdbx_ffi.MdbxHealthIssue as NativeMdbxHealthIssue
import uniffi.mdbx_ffi.MdbxHealthIssueSeverity as NativeMdbxHealthIssueSeverity
import uniffi.mdbx_ffi.MdbxHealthRepairApplyResult as NativeMdbxHealthRepairApplyResult
import uniffi.mdbx_ffi.MdbxHealthRepairChoice as NativeMdbxHealthRepairChoice
import uniffi.mdbx_ffi.MdbxHealthRepairDecision as NativeMdbxHealthRepairDecision
import uniffi.mdbx_ffi.MdbxHealthRepairItem as NativeMdbxHealthRepairItem
import uniffi.mdbx_ffi.MdbxHealthRepairItemKind as NativeMdbxHealthRepairItemKind
import uniffi.mdbx_ffi.MdbxHealthRepairPlan as NativeMdbxHealthRepairPlan
import uniffi.mdbx_ffi.MdbxHealthRepairStatus as NativeMdbxHealthRepairStatus
import uniffi.mdbx_ffi.MdbxSnapshotKind
import uniffi.mdbx_ffi.MdbxSnapshotStructureNode
import uniffi.mdbx_ffi.MdbxVault
import uniffi.mdbx_ffi.MdbxTigaScope
import uniffi.mdbx_ffi.MdbxTigaScopeType
import uniffi.mdbx_ffi.MdbxWriteCommand
import uniffi.mdbx_ffi.defaultWriteOperationLimits

class Mdbx2Repository(
    context: Context,
    private val databaseDao: LocalMdbxDatabaseDao,
    private val securityManager: SecurityManager,
    private val passwordEntryDao: PasswordEntryDao? = null,
    private val secureItemDao: SecureItemDao? = null,
    private val customFieldDao: CustomFieldDao? = null
) : MdbxRepository {
    private val appContext = context.applicationContext

    internal suspend fun exportCompleteBackup(databaseId: Long, output: java.io.OutputStream,
        expectedSource: String? = null, requestAuthorization: () -> Unit = {}) = withContext(Dispatchers.IO) {
        val session = mdbxAttachmentAuthorization()
        val request = kotlin.coroutines.coroutineContext
        fun authorize() { request.ensureActive(); requestAuthorization(); session() }
        val staging = File(appContext.cacheDir, "mdbx-backup-${UUID.randomUUID()}")
        check(staging.mkdir())
        try {
            val identity = sessions.withNativeReadVault(databaseId) { source, vault ->
                authorize()
                check(expectedSource == null || expectedSource == MdbxOperationJournal.source(source))
                vault.createBackup(File(staging, "vault.mdbx").absolutePath)
                authorize()
                MdbxOperationJournal.source(source) to vault.info().vaultId
            }
            sessions.withNativeReadVault(databaseId) { source, vault ->
                authorize()
                check(identity == (MdbxOperationJournal.source(source) to vault.info().vaultId))
            }
            MdbxCompleteBackupArchive.write(staging, output, ::authorize)
        } finally { staging.deleteRecursively() }
    }

    internal suspend fun restoreCompleteBackup(input: java.io.InputStream, credential: MdbxVaultCredential): File = withContext(Dispatchers.IO) {
        val session = mdbxAttachmentAuthorization()
        val request = kotlin.coroutines.coroutineContext
        fun authorize() { request.ensureActive(); session() }
        val staging = File(appContext.cacheDir, "mdbx-restore-${UUID.randomUUID()}")
        check(staging.mkdir())
        val destination = File(File(appContext.filesDir, "mdbx2").also { check(it.mkdirs() || it.isDirectory) }, "${UUID.randomUUID()}.mdbx")
        val working = credential.copy(keyFileBytes = credential.keyFileBytes?.clone(), deviceKeyBytes = credential.deviceKeyBytes?.clone())
        try {
            val file = MdbxCompleteBackupArchive.read(input, staging, ::authorize)
            Mdbx2NativeRuntime.ensureLoaded()
            authorize()
            sessions.restoreArchive(file, destination, working)
            authorize()
            destination
        } catch (error: Throwable) {
            sessions.deleteOwnedVaultFile(destination)
            throw error
        } finally {
            working.keyFileBytes?.fill(0); working.deviceKeyBytes?.fill(0)
            staging.deleteRecursively()
        }
    }
    private val syncStateStore by lazy {
        MdbxSyncStateStore(PasswordDatabase.getDatabase(appContext).mdbxSyncStateDao())
    }
    private val strings = AppLocaleStringResolver(appContext)
    private val externalStorage = Mdbx2ExternalStorage(appContext)
    internal val managerTree by lazy { MdbxNativeTreeTransfer(appContext, securityManager, sessions) }

    private val sessions = Mdbx2VaultSessionExecutor(
        context = appContext,
        databaseDao = databaseDao,
        securityManager = securityManager,
        externalStorage = externalStorage
    )
    private val attachmentStorage = AttachmentStorage(appContext)
    private val attachmentKeyVault = AttachmentKeyVault(securityManager)

    private val passwordActions by lazy { MdbxPasswordActions(appContext, PasswordDatabase.getDatabase(appContext), securityManager) }
    override suspend fun loadNativePassword(entry: PasswordEntry) = passwordActions.load(entry)
    private val passwordDetails by lazy { MdbxPasswordDetailReader(appContext, PasswordDatabase.getDatabase(appContext), securityManager) }
    override suspend fun readPasswordDetail(entry: PasswordEntry) = passwordDetails.load(entry)
    override suspend fun readPasswordDetailGroup(
        primary: PasswordDetailSnapshot,
        onVerifiedMembers: ((List<PasswordDetailSnapshot>) -> Unit)?,
    ) = passwordDetails.group(primary, onVerifiedMembers)
    override suspend fun saveNativePasswords(
        entries: List<PasswordEntry>,
        newEntryFields: ((PasswordEntry) -> List<CustomFieldDraft>)?,
    ) = passwordActions.save(entries, newEntryFields)

    override suspend fun moveNativePasswordsToFolder(
        entries: List<PasswordEntry>,
        folderId: String?,
        onCommitted: () -> Unit,
    ) {
        if (entries.isEmpty()) return
        requireNativeMdbxEditorWriteWithinLimit(entries.size, 0)
        val databaseId = requireNotNull(entries.first().mdbxDatabaseId)
        require(entries.all { it.mdbxDatabaseId == databaseId })
        val browser = nativeBrowser(databaseId)
        val values = entries.map { entry ->
            val reference = requireNotNull(MdbxNativeReference.decode(entry.mdbxNativeRef)) {
                "Reload the MDBX entry before moving it"
            }
            val summary = browser.objects.getValue(reference.objectId)
            check(reference.databaseId == databaseId && reference.revision == summary.revision &&
                reference.collectionId == summary.collectionId && reference.type == summary.type) {
                "MDBX entry changed; reload before moving"
            }
            summary
        }
        managerBatch.move(databaseId, values, folderId, onCommitted)
    }

    private val passkeyEditor by lazy { MdbxNativePasskeyEditor(appContext, PasswordDatabase.getDatabase(appContext), securityManager) }
    override suspend fun loadNativePasskey(passkey: PasskeyEntry, request: (() -> Boolean)?) = passkeyEditor.load(passkey, request)
    override suspend fun saveNativePasskeys(passkeys: List<PasskeyEntry>, delete: Boolean, request: (() -> Boolean)?) = passkeyEditor.save(passkeys, delete, request)

    private val secureEditor by lazy { MdbxNativeSecureEditor(appContext, PasswordDatabase.getDatabase(appContext), securityManager) }
    override suspend fun reorderNativeSecureItems(items: List<SecureItem>) = secureEditor.reorder(items)
    override suspend fun loadNativeSecureItem(item: SecureItem) = secureEditor.load(item)
    override suspend fun saveNativeSecureItems(items: List<SecureItem>) = secureEditor.save(items)

    override suspend fun requiresStrictMutationConsistency(databaseId: Long): Boolean = true

    internal suspend fun readAutofillSnapshot(databaseId: Long, checkActive: () -> Unit): MdbxAutofillSnapshot =
        sessions.withAutofillReadVault(databaseId, checkActive) { _, vault, namespace, checkRequest ->
            MdbxAutofillReader.snapshot(vault, databaseId, namespace, securityManager::decryptDataIfMonicaCiphertext, checkRequest)
        }

    internal suspend fun readAutofillLoginSnapshot(databaseId: Long, checkActive: () -> Unit): MdbxAutofillSnapshot =
        sessions.withAutofillReadVault(databaseId, checkActive) { _, vault, namespace, checkRequest ->
            MdbxAutofillReader.snapshot(vault, databaseId, namespace,
                securityManager::decryptDataIfMonicaCiphertext, checkRequest, loginOnly = true)
        }

    internal suspend fun readAutofillCredential(databaseId: Long, objectId: String, expectedRevision: String,
        checkActive: () -> Unit): MdbxAutofillCredential? =
        sessions.withAutofillReadVault(databaseId, checkActive) { _, vault, namespace, checkRequest ->
            MdbxAutofillReader.credential(vault, databaseId, namespace, objectId, expectedRevision,
                securityManager::decryptDataIfMonicaCiphertext, checkRequest)
        }

    internal suspend fun readAutofillWallet(databaseId: Long, objectId: String, expectedRevision: String,
        checkActive: () -> Unit): MdbxAutofillWallet? =
        sessions.withAutofillReadVault(databaseId, checkActive) { _, vault, namespace, checkRequest ->
            MdbxAutofillReader.wallet(vault, databaseId, namespace, objectId, expectedRevision, checkRequest)
        }

    /** No native compare-and-swap API is available: confirm existing bindings, never overwrite. */
    internal suspend fun patchAutofillUriBinding(databaseId: Long, objectId: String, expectedRevision: String,
        website: String?, appPackageName: String?, appName: String?, checkActive: () -> Unit): Boolean {
        val current = readAutofillCredential(databaseId, objectId, expectedRevision, checkActive)?.entry ?: return false
        checkActive()
        return (website == null || website == current.website) &&
            (appPackageName == null || appPackageName == current.appPackageName) &&
            (appName == null || appName == current.appName)
    }

    override suspend fun requireRoomMirrorAllowed(databaseId: Long) {
        val database = databaseDao.getDatabaseById(databaseId) ?: error("MDBX database not found")
        requireMdbxAppReplicaAllowed(database)
    }

    suspend fun createInitializedVaultFile(
        tigaMode: MdbxTigaMode,
        password: String
    ): File = sessions.createInitializedVaultFile(tigaMode, password)

    internal suspend fun createInitializedVaultFile(
        tigaMode: MdbxTigaMode,
        credential: MdbxVaultCredential
    ): File = sessions.createInitializedVaultFile(tigaMode, credential)

    suspend fun deleteOwnedVaultFile(file: File): Boolean = sessions.deleteOwnedVaultFile(file)

    internal suspend fun createExternalDocument(
        treeUri: Uri,
        displayName: String,
        workingCopy: File
    ): Mdbx2ExternalDocument = sessions.createExternalDocument(treeUri, displayName, workingCopy)

    internal suspend fun deleteCreatedExternalDocument(document: Mdbx2ExternalDocument) {
        sessions.deleteCreatedExternalDocument(document)
    }

    internal suspend fun copyExternalDocumentToOwnedFile(
        sourceUri: Uri,
        sourceTreeUri: Uri? = null
    ): File = sessions.copyExternalDocumentToOwnedFile(sourceUri, sourceTreeUri)

    internal fun hasNativeProjectSchema(file: File): Boolean {
        val flags = android.database.sqlite.SQLiteDatabase.OPEN_READONLY or
            android.database.sqlite.SQLiteDatabase.NO_LOCALIZED_COLLATORS
        return android.database.sqlite.SQLiteDatabase.openDatabase(file.path, null, flags, { _ -> }).use { db ->
            db.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name IN ('projects','folders')", null)
                .use { rows -> rows.count == 1 && rows.moveToFirst() && rows.getString(0) == "projects" }
        }
    }

    internal suspend fun inspectVaultFormat(file: File): String? = sessions.inspectVaultFormat(file)

    internal suspend fun validatePasswordVaultFile(file: File, password: String) {
        sessions.validatePasswordVaultFile(file, password)
    }

    internal suspend fun validateVaultFile(file: File, credential: MdbxVaultCredential): MdbxTigaMode =
        sessions.validateVaultFile(file, credential)

    /** Authenticated native policy, not the editable Room mode label, is authoritative. */
    internal suspend fun requireRemoteSyncInfo(databaseId: Long): uniffi.mdbx_ffi.VaultInfo {
        val database = databaseDao.getDatabaseById(databaseId) ?: error("MDBX database not found")
        require(database.tigaModeEnum != MdbxTigaMode.GLITTER &&
            !takagi.ru.monica.repository.MdbxClientModePolicy.isEnvelope(database.encryptedPassword)) {
            "Glitter is not supported by the Android client."
        }
        return sessions.withNativeReadVault(databaseId) { _, vault ->
            requireMdbxRemoteVaultAllowed(vault)
            vault.info()
        }
    }

    internal suspend fun validateRemoteVaultFile(file: File, credential: MdbxVaultCredential): MdbxTigaMode {
        val mode = validateVaultFile(file, credential)
        require(mode != MdbxTigaMode.GLITTER) {
            "Glitter is not supported by the Android client."
        }
        return mode
    }

    /** An unknown remote file is only staging data until its authenticated policy is accepted. */
    internal suspend fun downloadRemoteVaultFile(
        file: File,
        credential: MdbxVaultCredential,
        download: suspend (File) -> Unit
    ): MdbxTigaMode {
        require(sessions.isOwnedVaultFile(file) && !file.exists()) {
            "Remote bootstrap requires a new app-owned temporary file"
        }
        return try {
            download(file)
            validateRemoteVaultFile(file, credential)
        } catch (error: Throwable) {
            withContext(kotlinx.coroutines.NonCancellable) {
                check(deleteOwnedVaultFile(file)) { "Cannot clean up rejected remote bootstrap" }
            }
            throw error
        }
    }

    internal suspend fun saveNativeObject(databaseId: Long, original: MdbxNativeObjectDetail?, title: String, type: String,
        payload: String, uploads: List<NativeApiTokenUpload> = emptyList(), removedAttachmentIds: Set<String> = emptySet(), targetCollectionId: String? = null): String =
        MdbxNativeObjectEditor(appContext, securityManager, sessions).save(databaseId, original, title, type, payload, uploads, removedAttachmentIds, targetCollectionId)

    internal suspend fun saveNativeObjectLocally(databaseId: Long, original: MdbxNativeObjectDetail?, title: String, type: String,
        payload: String, uploads: List<NativeApiTokenUpload> = emptyList(), removedAttachmentIds: Set<String> = emptySet(), targetCollectionId: String? = null): String =
        MdbxPublicationBoundary.local {
            saveNativeObject(databaseId, original, title, type, payload, uploads, removedAttachmentIds, targetCollectionId)
        }

    internal suspend fun deleteNativeObject(databaseId: Long, original: MdbxNativeObjectDetail) =
        sessions.withUserMutatingVault(databaseId) { _, vault -> deleteMdbxNativeObject(vault, original) }

    internal suspend fun readNativeAttachment(databaseId: Long, original: MdbxNativeObjectDetail, attachmentId: String): ByteArray =
        sessions.withNativeReadVault(databaseId, MdbxTigaScope(MdbxTigaScopeType.ENTRY, original.summary.id)) { _, vault ->
            readMdbxNativeAttachment(vault, original, attachmentId)
        }

    internal suspend fun <T> withPublishedRemoval(databaseId: Long, block: suspend () -> T): T =
        sessions.withPublishedRemoval(databaseId, block)

    internal suspend fun refreshExternalWorkingCopy(databaseId: Long) {
        sessions.refreshExternalWorkingCopy(databaseId)
    }

    internal suspend fun <T> withVaultForSync(
        databaseId: Long,
        block: suspend (LocalMdbxDatabase, MdbxVault) -> T
    ): T = sessions.withPublicationVault(databaseId, block)

    internal suspend fun <T> withReadVaultForSync(
        databaseId: Long,
        block: (LocalMdbxDatabase, MdbxVault) -> T
    ): T = sessions.withNativeReadVault(databaseId, block = block)

    internal suspend fun completeRemoteSync(databaseId: Long, report: Mdbx2RemoteSyncReport): MdbxSyncStatus =
        sessions.completeRemoteSync(databaseId, report)

    /** Read native objects directly; no Room password projection or type conversion. */
    suspend fun listNativeApiTokens(databaseId: Long): List<NativeApiTokenSummary> =
        sessions.withNativeReadVault(databaseId) { database, vault ->
            if (database.tigaModeEnum == MdbxTigaMode.GLITTER ||
                takagi.ru.monica.repository.MdbxClientModePolicy.isEnvelope(database.encryptedPassword)) return@withNativeReadVault emptyList()
            val collections = vault.listAllProjects()
            val rootCollectionId = Mdbx2VaultSessionExecutor.rootProjectId(vault.info().vaultId)
            val byId = collections.associateBy { it.collectionId }
            collections.flatMap { collection ->
                val favorites by lazy { NativeApiTokenFavorites.entryIds(vault, collection.collectionId) }
                val ancestors = linkedSetOf<String>()
                var parentId = collection.groupId
                while (parentId != null && parentId != collection.collectionId && ancestors.add(parentId)) {
                    parentId = byId[parentId]?.groupId
                }
                val categoryTitle = (ancestors.toList().asReversed().mapNotNull { byId[it]?.title } + collection.title).joinToString(" / ")
                buildList {
                    var cursor: String? = null
                    do {
                        val page = vault.listObjectSummaries(collection.collectionId, ApiTokenPayload.NATIVE_TYPE, 100u, cursor)
                        page.items.filterNot { it.deleted }.forEach { entry ->
                            add(NativeApiTokenSummary(databaseId, entry.objectId, collection.collectionId, categoryTitle,
                                entry.title, ancestors.toList(), isFavorite = entry.objectId in favorites,
                                updatedAt = runCatching { Instant.parse(entry.updatedAt).toEpochMilli() }.getOrDefault(0L),
                                isRootCollection = collection.collectionId == rootCollectionId))
                        }
                        cursor = page.nextCursor
                    } while (cursor != null)
                }
            }
        }

    suspend fun readNativeApiToken(summary: NativeApiTokenSummary): NativeApiToken =
        sessions.withNativeReadVault(summary.databaseId,
            uniffi.mdbx_ffi.MdbxTigaScope(uniffi.mdbx_ffi.MdbxTigaScopeType.ENTRY, summary.entryId)) { database, vault ->
            requireMdbxAppReplicaAllowed(database)
            val entry = vault.revealObjectWithLimits(summary.entryId,
                uniffi.mdbx_ffi.MdbxObjectDisclosureLimits(ApiTokenPayload.MAX_BYTES.toULong())).`object`
                ?: error("Native token disclosure was not authorized")
            check(!entry.deleted && entry.objectTypeId == ApiTokenPayload.NATIVE_TYPE && entry.collectionId == summary.collectionId)
            NativeApiToken(summary.copy(title = entry.title,
                isFavorite = NativeApiTokenFavorites.assignments(vault, entry.objectId, entry.collectionId).isNotEmpty()),
                entry.payloadJson, NativeApiTokenExtrasStore.read(vault, entry.objectId),
                nativeTokenAttachments(vault, entry.collectionId, entry.objectId), entry.payloadSchemaVersion,
                MdbxNativeReference.from(database.id, vault.info().vaultId, requireNotNull(vault.getObjectSummary(entry.objectId))).encode())
        }

    /** Detail/editor navigation reads one object, not every token in the database. */
    suspend fun readNativeApiToken(databaseId: Long, entryId: String): NativeApiToken =
        sessions.withNativeReadVault(databaseId,
            uniffi.mdbx_ffi.MdbxTigaScope(uniffi.mdbx_ffi.MdbxTigaScopeType.ENTRY, entryId)) { database, vault ->
            requireMdbxAppReplicaAllowed(database)
            val entry = vault.revealObjectWithLimits(entryId,
                uniffi.mdbx_ffi.MdbxObjectDisclosureLimits(ApiTokenPayload.MAX_BYTES.toULong())).`object`
                ?: error("Native token disclosure was not authorized")
            check(!entry.deleted && entry.objectTypeId == ApiTokenPayload.NATIVE_TYPE)
            val collections = vault.listAllProjects().associateBy { it.collectionId }
            val collection = collections[entry.collectionId]
            val ancestors = linkedSetOf<String>()
            var parentId = collection?.groupId
            while (parentId != null && ancestors.add(parentId)) parentId = collections[parentId]?.groupId
            val path = (ancestors.toList().asReversed().mapNotNull { collections[it]?.title } +
                listOfNotNull(collection?.title)).joinToString(" / ")
            NativeApiToken(NativeApiTokenSummary(databaseId, entry.objectId, entry.collectionId,
                path, entry.title, ancestors.toList(),
                isFavorite = NativeApiTokenFavorites.assignments(vault, entry.objectId, entry.collectionId).isNotEmpty()),
                entry.payloadJson, NativeApiTokenExtrasStore.read(vault, entry.objectId),
                nativeTokenAttachments(vault, entry.collectionId, entry.objectId), entry.payloadSchemaVersion,
                MdbxNativeReference.from(database.id, vault.info().vaultId, requireNotNull(vault.getObjectSummary(entry.objectId))).encode())
        }

    suspend fun saveNativeApiToken(
        databaseId: Long,
        original: NativeApiToken?,
        title: String,
        payload: String,
        collectionId: String? = null,
        isFavorite: Boolean = original?.summary?.isFavorite ?: false,
        metadata: String = original?.extras?.payload ?: ApiTokenMetadata.empty(),
        createdEntryId: String? = null,
        uploads: List<NativeApiTokenUpload> = emptyList(),
        removedAttachmentIds: Set<String> = emptySet(),
    ): NativeApiTokenSummary {
        requireRoomMirrorAllowed(databaseId)
        require(ApiTokenPayload.isValidStorageName(title))
        require(ApiTokenPayload.isValidForStorage(payload)) { "Invalid native token payload" }
        require(ApiTokenMetadata.isValid(metadata)) { "Invalid token custom fields" }
        val secret = ApiTokenPayload.text(ApiTokenPayload.decode(payload), "token")
        require(secret.length < 16 || !title.contains(secret))
        val requestedPayload = ApiTokenPayload.forStorage(payload, title)
        val storedPayload = if (original == null) requestedPayload else {
            val baseline = Json.parseToJsonElement(original.payload).jsonObject
            val fields = Json.parseToJsonElement(requestedPayload).jsonObject
            val owned = setOf("schema", "provider", "api_base", "token", "note")
            JsonObject(baseline + fields.filterKeys { it in owned }).toString()
        }
        require(original == null || original.summary.databaseId == databaseId)
        require(original == null || createdEntryId == null)
        require(original == null || (original.payloadSchemaVersion == 1u && ApiTokenPayload.decode(original.payload) != null)) {
            "This native token format is read-only"
        }
        val journal = MdbxOperationJournal(appContext, securityManager, "token")
        return journal.withLock(databaseId) {
        val session = mdbxAttachmentAuthorization()
        val request = kotlinx.coroutines.currentCoroutineContext()
        fun authorize() { request.ensureActive(); session() }
        val uploadBytes = mutableListOf<ByteArray>()
        try {
        var uploadTotal = 0L
        for (upload in uploads) {
            authorize()
            val bytes = upload.open().use { NativeApiTokenAssets.readBounded(it, NativeApiTokenAssets.MAX_BYTES - uploadTotal) }
            uploadBytes += bytes; uploadTotal += bytes.size
            NativeApiTokenAssets.validate(bytes, upload.expectedSize, upload.expectedSha256)
        }
        val hash = MdbxOperationJournal.digest(JsonArray(listOf(databaseId.toString(), original?.summary?.entryId.orEmpty(),
            original?.payload.orEmpty(), MdbxNativeReference.decode(original?.nativeRef)?.revision.orEmpty(), title, storedPayload, collectionId ?: "<default>",
            isFavorite.toString(), metadata, createdEntryId.orEmpty(), removedAttachmentIds.sorted().toString())
            .map(::JsonPrimitive) + uploads.mapIndexed { index, value -> JsonArray(listOf(value.fileName, value.mimeType,
                NativeApiTokenAssets.digest(uploadBytes[index])).map(::JsonPrimitive)) }).toString())
        sessions.flushExternalWorkingCopy(databaseId, onlyIfPending = true)
        val saved = sessions.withMutatingVault(databaseId) { database, vault ->
            authorize(); requireMdbxAppReplicaAllowed(database)
            val revision = vault.getVaultRevision()
            val sourceId = MdbxOperationJournal.source(database)
            var previous = journal.readForWrite(databaseId)
            previous?.let { pending ->
                check(pending.source == sourceId && pending.vaultId == revision.vaultId) { "MDBX token source changed; preserve recovery materials" }
                if (vault.getOperationReceipt(pending.operationId) != null) {
                    if (pending.requestHash == hash) {
                        val id = pending.targets.single().objectId
                        val current = requireNotNull(vault.getObjectSummary(id))
                        return@withMutatingVault NativeApiTokenSummary(databaseId, id, current.collectionId,
                            vault.getCollectionSummary(current.collectionId)?.title.orEmpty(), current.title,
                            isFavorite = NativeApiTokenFavorites.assignments(vault, id, current.collectionId).isNotEmpty())
                    }
                    journal.complete(databaseId, pending.operationId); previous = null
                } else {
                    check(pending.requestHash == hash && pending.revisionHash == MdbxOperationJournal.digest(revision.toString())) {
                        "A previous MDBX token write is unresolved; retry it first"
                    }
                }
            }
            val operationId = previous?.operationId ?: UUID.randomUUID().toString()
            fun identity(kind: String) = UUID.nameUUIDFromBytes("token:$operationId:$kind".toByteArray()).toString()
            val collections = vault.listAllProjects()
            val rootId = Mdbx2VaultSessionExecutor.rootProjectId(vault.info().vaultId)
            val targetId = collectionId?.takeIf { it.isNotBlank() }
                ?: original?.summary?.collectionId?.takeUnless { collectionId == "" }
                ?: rootId
            val collection = collections.firstOrNull { it.collectionId == targetId }
            check(collection != null || targetId == rootId) { "Native token collection is no longer available" }
            val entryId = original?.summary?.entryId ?: createdEntryId ?: previous?.targets?.single()?.objectId ?: identity("entry")
            val favoriteAssignments = original?.let {
                NativeApiTokenFavorites.assignments(vault, entryId, it.summary.collectionId)
            }.orEmpty()
            val command = if (original == null) {
                check(vault.getObjectSummary(entryId) == null) { "A native object with this identity already exists in the destination" }
                MdbxWriteCommand.CreateEntry(entryId, targetId, ApiTokenPayload.NATIVE_TYPE, title, storedPayload)
            } else {
                requireNotNull(MdbxNativeReference.decode(original.nativeRef)) { "Reopen this token before editing" }
                    .requireCurrent(databaseId, revision.vaultId, requireNotNull(vault.getObjectSummary(entryId)))
                val current = vault.revealObjectWithLimits(entryId,
                    uniffi.mdbx_ffi.MdbxObjectDisclosureLimits(ApiTokenPayload.MAX_BYTES.toULong())).`object`
                    ?: error("Native token disclosure was not authorized")
                check(!current.deleted && current.objectTypeId == ApiTokenPayload.NATIVE_TYPE && current.collectionId == original.summary.collectionId)
                check(current.payloadJson == original.payload && current.title == original.summary.title &&
                    favoriteAssignments.isNotEmpty() == original.summary.isFavorite) {
                    "Native token changed; reload before saving"
                }
                original.extras?.let { require(vault.getObjectLabelSummary(it.labelId)?.payloadSchemaVersion == 1u) {
                    "This native token metadata is read-only"
                } }
                val currentExtras = NativeApiTokenExtrasStore.read(vault, entryId)
                check(currentExtras?.labelId == original.extras?.labelId && currentExtras?.payload == original.extras?.payload &&
                    currentExtras?.assignmentId == original.extras?.assignmentId) {
                    "Token custom fields changed; reload before saving"
                }
                MdbxWriteCommand.UpdateEntry(entryId, targetId, ApiTokenPayload.NATIVE_TYPE, title, storedPayload)
            }
            val previousAttachments = original?.attachments.orEmpty()
            if (original != null) check(nativeTokenAttachments(vault, original.summary.collectionId, entryId) == previousAttachments) {
                "Native attachments changed; reload before saving"
            }
            require(removedAttachmentIds.all { id -> previousAttachments.any { it.id == id } })
            val moving = original != null && original.summary.collectionId != targetId
            val retainedAttachments = previousAttachments.filterNot { it.id in removedAttachmentIds }
            require(retainedAttachments.size + uploads.size <= NativeApiTokenAssets.MAX_COUNT)
            val commands = buildList {
                // CLI-created vaults need not contain Android's conventional root collection.
                if (collection == null) add(MdbxWriteCommand.CreateProject(rootId, Mdbx2VaultSessionExecutor.ROOT_PROJECT_TITLE))
                // Labels belong to one collection; remove old assignments before moving.
                if (!isFavorite || moving) favoriteAssignments.forEach {
                    add(MdbxWriteCommand.RemoveObjectLabelAssignment(it.assignmentId))
                }
                if (original != null && moving) {
                    original.extras?.let { add(MdbxWriteCommand.RemoveObjectLabelAssignment(it.assignmentId)) }
                    add(MdbxWriteCommand.MoveEntry(entryId, original.summary.collectionId, targetId))
                }
                if (original == null || original.summary.title != title ||
                    Json.parseToJsonElement(original.payload) != Json.parseToJsonElement(storedPayload)) add(command)
                if (isFavorite && (favoriteAssignments.isEmpty() || moving)) {
                    addAll(NativeApiTokenFavorites.addCommands(vault, entryId, targetId, collection != null, ::identity))
                }
                addAll(NativeApiTokenExtrasStore.writeCommands(entryId, targetId, original?.extras, metadata, moving, ::identity))
            }
            val content = mutableListOf<ByteArray>()
            try {
                val attachmentCommands = mutableListOf<uniffi.mdbx_ffi.MdbxAttachmentBatchCommand>()
                val expected = retainedAttachments.toMutableList()
                var total = 0L
                // The native MoveEntry transaction preserves attachment IDs and encrypted blobs.
                uploads.forEachIndexed { index, upload ->
                    require(upload.fileName.isNotBlank() && upload.fileName.length <= 512)
                    val bytes = uploadBytes[index]
                    content += bytes
                    NativeApiTokenAssets.validate(bytes, upload.expectedSize, upload.expectedSha256)
                    total += bytes.size
                    val id = identity("attachment:$index")
                    expected += NativeApiTokenAttachment(id, upload.fileName, upload.mimeType, bytes.size.toLong(), NativeApiTokenAssets.digest(bytes))
                    attachmentCommands += uniffi.mdbx_ffi.MdbxAttachmentBatchCommand.Create(
                        id, targetId, entryId, upload.fileName, upload.mimeType, bytes)
                }
                // A snapshot is published only when every referenced immutable asset exists.
                ApiTokenMetadata.customFields(metadata).filter { EmbeddedWalletContent.isMetadata(it.title) }.forEach { field ->
                    val snapshot = (EmbeddedWalletContent.read(field.value) as? EmbeddedWalletContent.ReadResult.Available)?.snapshot
                        ?: return@forEach // Preserve unsupported future metadata verbatim.
                    snapshot.assets.forEach { asset ->
                        val match = expected.singleOrNull { it.fileName == asset.name }
                            ?: error("Copied wallet attachment is missing or ambiguous")
                        require(match.size == asset.size && match.sha256 == asset.sha256)
                        if (!moving && match in retainedAttachments) {
                            val bytes = vault.readAttachmentContent(match.id, NativeApiTokenAssets.MAX_BYTES.toULong())
                            try { NativeApiTokenAssets.validate(bytes, asset.size, asset.sha256) } finally { bytes.fill(0) }
                        }
                    }
                }
                previousAttachments.filter { it.id in removedAttachmentIds }.forEach {
                    attachmentCommands += uniffi.mdbx_ffi.MdbxAttachmentBatchCommand.Delete(it.id)
                }
                if (commands.isNotEmpty() || attachmentCommands.isNotEmpty()) {
                    val pending = previous ?: MdbxOperationJournal.Pending(sourceId, revision.vaultId, hash, operationId,
                        listOf(MdbxOperationJournal.Target("token", 0, entryId)), MdbxOperationJournal.digest(revision.toString()), hash)
                    if (previous == null) journal.writePrepared(databaseId, pending)
                    journal.commit(databaseId, pending, previous == null, ::authorize) {
                        vault.commitNativeOperation(revision, "monica-save-api-token", commands, attachmentCommands, operationId,
                            limits = uniffi.mdbx_ffi.MdbxCompositeWriteOperationLimits(defaultWriteOperationLimits(),
                                uniffi.mdbx_ffi.MdbxAttachmentBatchLimits(256uL, NativeApiTokenAssets.MAX_BYTES.toULong(),
                                    NativeApiTokenAssets.MAX_BYTES.toULong(), ATTACHMENT_CHUNK_BYTES.toULong())))
                    }
                }
                authorize()
            } finally { content.forEach { it.fill(0) } }
            NativeApiTokenSummary(databaseId, entryId, targetId, collection?.title ?: "Monica", title, isFavorite = isFavorite)
        }
        sessions.flushExternalWorkingCopy(databaseId, onlyIfPending = true)
        authorize()
        // Keep the last receipt until a distinct request replaces it, including process death
        // between native publication and the caller observing the result.
        saved
        } finally { uploadBytes.forEach { it.fill(0) } }
        }
    }

    suspend fun deleteNativeApiToken(original: NativeApiToken) {
        val summary = original.summary
        requireRoomMirrorAllowed(summary.databaseId)
        val ref = requireNotNull(MdbxNativeReference.decode(original.nativeRef))
        val hash = MdbxOperationJournal.digest("delete-token:${summary.entryId}:${ref.revision}:${original.extras}:${original.attachments}")
        journaledMdbxWrite(appContext, securityManager, sessions, summary.databaseId, "token", summary.entryId, hash) { vault, revision ->
            require(original.payloadSchemaVersion == 1u)
            requireNotNull(MdbxNativeReference.decode(original.nativeRef)).requireCurrent(summary.databaseId,
                revision.vaultId, requireNotNull(vault.getObjectSummary(summary.entryId)))
            val current = vault.revealObjectWithLimits(summary.entryId,
                uniffi.mdbx_ffi.MdbxObjectDisclosureLimits(ApiTokenPayload.MAX_BYTES.toULong())).`object`
                ?: error("Native token disclosure was not authorized")
            check(!current.deleted && current.objectTypeId == ApiTokenPayload.NATIVE_TYPE &&
                current.collectionId == summary.collectionId && current.payloadJson == original.payload &&
                current.title == summary.title && NativeApiTokenExtrasStore.read(vault, summary.entryId)?.payload == original.extras?.payload &&
                NativeApiTokenFavorites.assignments(vault, summary.entryId, summary.collectionId).isNotEmpty() == summary.isFavorite)
            check(nativeTokenAttachments(vault, summary.collectionId, summary.entryId) == original.attachments) {
                "Native attachments changed; reload before deleting"
            }
            val commands = listOf(MdbxWriteCommand.DeleteEntry(summary.entryId, summary.collectionId))
            MdbxNativeMutationPlan(commands,
                original.attachments.map { uniffi.mdbx_ffi.MdbxAttachmentBatchCommand.Delete(it.id) })
        }
    }

    /** Copy commits first. A concurrent source edit prevents deletion rather than losing the newer data. */
    suspend fun transferNativeApiToken(summary: NativeApiTokenSummary, targetDatabaseId: Long,
        targetFolderId: String?, copy: Boolean): NativeApiTokenSummary {
        val captured = managerCapture(summary.databaseId, summary.entryId).copy(retainIdentity = !copy)
        try {
            if (!copy && summary.databaseId == targetDatabaseId) {
                managerMove(targetDatabaseId, captured.summary, targetFolderId)
                return readNativeApiToken(targetDatabaseId, summary.entryId).summary
            }
            val groups = mutableMapOf<String, String>()
            val ids = managerBatch.copy(targetDatabaseId, listOf(captured), targetFolderId, groups)
            if (!copy) managerBatch.deleteAfterCopy(summary.databaseId, targetDatabaseId,
                ids, listOf(captured), targetFolderId, groups)
            val saved = readNativeApiToken(targetDatabaseId, ids.single()).summary
            managerBatch.complete(targetDatabaseId, ids)
            return saved
        } finally { captured.clear() }
    }

    private fun nativeTokenAttachments(vault: MdbxVault, collectionId: String, entryId: String): List<NativeApiTokenAttachment> =
        vault.listAttachments(collectionId, entryId).filter { !it.deleted && it.entryId == entryId }.map {
            NativeApiTokenAttachment(it.attachmentId, it.fileName, it.mediaType ?: DEFAULT_MIME_TYPE,
                it.originalSize.toLong(), it.contentHash)
        }.sortedBy { it.id }

    suspend fun readNativeApiTokenAttachment(token: NativeApiToken, attachmentId: String): ByteArray =
        sessions.withNativeReadVault(token.summary.databaseId,
            uniffi.mdbx_ffi.MdbxTigaScope(uniffi.mdbx_ffi.MdbxTigaScopeType.ENTRY, token.summary.entryId)) { database, vault ->
            requireMdbxAppReplicaAllowed(database)
            val entry = vault.revealObjectWithLimits(token.summary.entryId,
                uniffi.mdbx_ffi.MdbxObjectDisclosureLimits(ApiTokenPayload.MAX_BYTES.toULong())).`object`
                ?: error("Native token disclosure was not authorized")
            check(!entry.deleted && entry.objectTypeId == ApiTokenPayload.NATIVE_TYPE && entry.collectionId == token.summary.collectionId)
            val expected = token.attachments.single { it.id == attachmentId }
            check(nativeTokenAttachments(vault, entry.collectionId, entry.objectId).any { it == expected })
            val bytes = vault.readAttachmentContent(attachmentId, NativeApiTokenAssets.MAX_BYTES.toULong())
            try { NativeApiTokenAssets.validate(bytes, expected.size, expected.sha256); bytes }
            catch (error: Throwable) { bytes.fill(0); throw error }
        }

    internal suspend fun nativeBrowser(databaseId: Long): MdbxNativeBrowser =
        sessions.withNativeReadVault(databaseId) { _, vault -> readMdbxNativeBrowser(vault) }

    internal suspend fun deviceSyncRevision(databaseId: Long): String = getCurrentHeadCommitId(databaseId).orEmpty()

    internal suspend fun deviceSyncPasswords(databaseId: Long): List<takagi.ru.monica.lansync.DevicePasswordSnapshot> =
        sessions.withNativeReadVault(databaseId) { database, vault ->
            requireMdbxAppReplicaAllowed(database)
            readDeviceSyncPasswords(database.id, vault)
        }

    private fun readDeviceSyncPasswords(databaseId: Long, vault: MdbxVault, target: String? = null): List<takagi.ru.monica.lansync.DevicePasswordSnapshot> {
            val root = Mdbx2VaultSessionExecutor.rootProjectId(vault.info().vaultId)
            return buildList {
                if(target == null || target.startsWith("metadata:")) addAll(takagi.ru.monica.lansync.DeviceNativeRootMetadata(vault,databaseId).read()
                    .filter { target == null || it.localId == target }.map { it.copy(localId="mdbx:$databaseId:${it.localId}",scope="mdbx:$databaseId") })
                val projects = vault.listAllProjects(includeDeleted = true)
                val logicalTitles = projects.associate { it.collectionId to deviceSyncFolderTitle(vault,it.collectionId,it.title) }
                val targetObject = target?.takeUnless { it.startsWith("folder:") || it.startsWith("metadata:") }?.let(vault::getObjectSummary)
                projects.forEach { project ->
                    val folderPath = deviceSyncFolderPath(project.collectionId, projects, root,logicalTitles)
                    if(folderPath.length() > 0 && (target == null || target == "folder:${project.collectionId}")) add(takagi.ru.monica.lansync.DeviceNativeFolderMetadata(vault,project.collectionId,databaseId).read(folderPath))
                    if(target != null && targetObject?.collectionId != project.collectionId) return@forEach
                    var cursor: String? = null
                    val seen = mutableSetOf<String>()
                    do {
                        val page = vault.listObjectSummaries(project.collectionId, null, 100u, cursor)
                        page.items.forEach { item ->
                            if(target != null && target != item.objectId) return@forEach
                            require(item.objectTypeId in takagi.ru.monica.lansync.DeviceVaultShape.types && item.payloadSchemaVersion == 1u) { "unsupported_vault_content" }
                            val payload = vault.getObject(item.collectionId, item.objectId)?.payloadJson ?: error("password_changed")
                            if(takagi.ru.monica.lansync.ExactJson.objectValue(payload).optBoolean("device_sync_staging")) return@forEach
                            // Third-party replicas remain owned by their existing connector.
                            val source = if (item.objectTypeId in listOf("login", "ssh-key")) takagi.ru.monica.lansync.DevicePasswordShape.nativePayload(takagi.ru.monica.lansync.ExactJson.objectValue(payload)) else takagi.ru.monica.lansync.ExactJson.objectValue(payload)
                            if (source.optBoolean("bitwarden_mode") || source.optBoolean("keepass_mode")) return@forEach
                            val folder = if (project.collectionId == root) "" else logicalTitles[project.collectionId].orEmpty()
                            val purged = item.deleted && source.optLong("deleted_at", -1) == 0L
                            var data = if (purged) takagi.ru.monica.lansync.ExactJson.objectValue() else if(item.objectTypeId in listOf("login", "ssh-key"))
                                takagi.ru.monica.lansync.DevicePasswordShape.fromNative(source, item.title, folder, item.objectTypeId, securityManager)
                            else if (item.objectTypeId == "passkey") takagi.ru.monica.lansync.DevicePasskeyShape.withRecord(
                                "native_${databaseId}_${sha256Hex(item.objectId.toByteArray()).take(12)}", item.title) {
                                takagi.ru.monica.lansync.DevicePasskeyShape.preparePayload(appContext, source)
                                takagi.ru.monica.lansync.DeviceVaultShape.normalize(source, item.title, folder, item.objectTypeId).also {
                                    takagi.ru.monica.lansync.DevicePasskeyShape.verify(it)
                                }
                            }
                            else takagi.ru.monica.lansync.DeviceVaultShape.normalize(source, item.title, folder, item.objectTypeId)
                            val assets = mutableListOf<takagi.ru.monica.lansync.DeviceVaultAsset>()
                            if(!purged) {
                                data.put("folder_path", folderPath).put("trashed", item.deleted)
                                val descriptors = takagi.ru.monica.lansync.ExactJson.arrayValue()
                                vault.listAttachments(project.collectionId, item.objectId).filterNot { it.deleted }.sortedWith(compareBy({it.contentHash}, {it.fileName})).forEach { attachment ->
                                    val hash = attachment.contentHash.lowercase()
                                    val savedList = source.optJSONArray("device_sync_assets") ?: takagi.ru.monica.lansync.ExactJson.arrayValue()
                                    val saved = (0 until savedList.length()).map(savedList::getJSONObject).firstOrNull { it.optString("local_id") == attachment.attachmentId }
                                    val descriptor = takagi.ru.monica.lansync.ExactJson.objectValue().put("id", hash).put("attachment_id", saved?.optString("attachment_id", attachment.attachmentId) ?: attachment.attachmentId)
                                        .put("file_name", attachment.fileName).put("media_type", attachment.mediaType ?: DEFAULT_MIME_TYPE).put("size", attachment.originalSize.toLong())
                                    if(saved?.has("image") == true) descriptor.put("image", saved.optBoolean("image"))
                                    if(saved?.has("icon") == true) descriptor.put("icon", saved.optBoolean("icon"))
                                    descriptors.put(descriptor)
                                    takagi.ru.monica.lansync.DeviceVaultShape.remapAssetPath(data,"mdbx:${attachment.attachmentId}","device-asset:$hash")
                                    source.optJSONObject("device_sync_images")?.optString(hash)?.takeIf { it.isNotBlank() }?.let { image -> takagi.ru.monica.lansync.DeviceVaultShape.remapAssetPath(data,image,"device-asset:$hash") }
                                    assets += takagi.ru.monica.lansync.DeviceVaultAsset(hash, attachment.attachmentId, databaseId, attachment.originalSize.toLong())
                                }
                                takagi.ru.monica.lansync.DeviceVaultShape.icons(data).forEachIndexed { index,value ->
                                    val bytes = takagi.ru.monica.lansync.DeviceVaultShape.readIcon(appContext,value)
                                    val hash = sha256Hex(bytes)
                                    descriptors.put(takagi.ru.monica.lansync.ExactJson.objectValue().put("id",hash).put("attachment_id","custom-icon:$index").put("file_name","icon-$index.png").put("media_type","image/png").put("size",bytes.size).put("icon",true))
                                    assets += takagi.ru.monica.lansync.DeviceVaultAsset(hash,"",databaseId,bytes.size.toLong(),icon=value)
                                    bytes.fill(0); takagi.ru.monica.lansync.DeviceVaultShape.remapAssetPath(data,value,"device-asset:$hash")
                                }
                                data.put("assets", descriptors)
                                data.put("labels", deviceSyncLabels(vault, item.objectId))
                                data.put("relations", source.optJSONArray("device_sync_pending_relations") ?: deviceSyncRelations(vault,item.objectId))
                            }
                            add(takagi.ru.monica.lansync.DevicePasswordSnapshot("mdbx:$databaseId:${item.objectId}", item.objectId,
                                "mdbx:$databaseId", deviceSyncGuard(vault, item.objectId), item.deleted, data, assets))
                        }
                        cursor = page.nextCursor
                        check(cursor == null || (page.items.isNotEmpty() && seen.add(cursor!!)))
                    } while (cursor != null)
                }
            }
        }

    private val deviceSyncWriter by lazy { MdbxDeviceSyncWriter(appContext, securityManager, sessions) }

    /** Compare and write under the same native lease used by ordinary edits. */
    internal suspend fun applyDeviceSyncPassword(databaseId: Long, nativeId: String?, globalId: String, expectedGuard: String?,
        deleted: Boolean, data: JSONObject, assetReader: (suspend (JSONObject) -> ByteArray)? = null): takagi.ru.monica.lansync.DevicePasswordSnapshot? =
        deviceSyncWriter.run(databaseId,
            MdbxOperationJournal.digest(takagi.ru.monica.lansync.ExactJson.arrayValue(listOf(nativeId.orEmpty(), globalId, expectedGuard.orEmpty(), deleted.toString(), data.toString())).toString()),
            nativeId ?: globalId,
            recover = { database, vault ->
                requireMdbxAppReplicaAllowed(database)
                val target = if(nativeId?.startsWith("metadata:") == true || data.optString("entry_type") == "vault-metadata")
                    "metadata:${nativeId?.removePrefix("metadata:") ?: globalId}"
                else if(nativeId?.startsWith("folder:") == true || data.optString("entry_type") == "folder")
                    "folder:${nativeId?.removePrefix("folder:") ?: globalId}" else nativeId ?: globalId
                readDeviceSyncPasswords(databaseId, vault, target).singleOrNull { it.localId == "mdbx:$databaseId:$target" }?.copy(globalId=globalId)
            }) { database, vault, mutation ->
            requireMdbxAppReplicaAllowed(database)
            check(takagi.ru.monica.security.SessionManager.isUnlocked.value) { "device_sync_locked" }
            val retainedTrash = deleted && data.optBoolean("trashed")
            if(nativeId?.startsWith("metadata:") == true || ((!deleted || retainedTrash) && data.optString("entry_type") == "vault-metadata")) {
                if(!deleted) takagi.ru.monica.lansync.DeviceVaultShape.validate(data)
                val owner = nativeId?.removePrefix("metadata:") ?: globalId
                val guard = takagi.ru.monica.lansync.DeviceNativeRootMetadata(vault,databaseId).apply(owner,expectedGuard,nativeId == null,deleted,data,mutation,assetReader) ?: return@run null
                return@run takagi.ru.monica.lansync.DevicePasswordSnapshot("mdbx:$databaseId:metadata:$owner",globalId,"mdbx:$databaseId",guard,deleted,data)
            }
            if(nativeId?.startsWith("folder:") == true || ((!deleted || retainedTrash) && data.optString("entry_type") == "folder")) {
                val folderId = nativeId?.removePrefix("folder:") ?: globalId
                val previous = vault.getCollectionSummary(folderId)
                if(nativeId != null && deviceSyncFolderGuard(vault,folderId) != expectedGuard.orEmpty()) return@run null
                val purge = deleted && !retainedTrash
                if(previous == null && purge) return@run takagi.ru.monica.lansync.DevicePasswordSnapshot("",globalId,"mdbx:$databaseId","",true,takagi.ru.monica.lansync.ExactJson.objectValue())
                val commands = if(purge) {
                    if(previous?.deleted == true) listOf(MdbxWriteCommand.RestoreProject(folderId,previous.groupId)) else emptyList()
                } else {
                    val path = takagi.ru.monica.lansync.ExactJson.arrayValue(data.getJSONObject("payload").getJSONArray("path").toString())
                    require(path.length() > 0) { "invalid_folder" }
                    path.getJSONObject(path.length()-1).put("id",folderId).put("title",data.getString("title"))
                    deviceSyncFolderCommands(vault,path,updateId=folderId,mutation=mutation)
                }
                takagi.ru.monica.lansync.DeviceNativeFolderMetadata(vault,folderId,databaseId).apply(data,deleted,commands,mutation,assetReader)
                return@run takagi.ru.monica.lansync.DevicePasswordSnapshot("mdbx:$databaseId:folder:$folderId", globalId, "mdbx:$databaseId", deviceSyncFolderGuard(vault,folderId), deleted, data)
            }
            if (!deleted || retainedTrash) {
                takagi.ru.monica.lansync.DeviceVaultShape.validate(data)
                if (data.getString("entry_type") == "passkey") takagi.ru.monica.lansync.DevicePasskeyShape.verify(data)
            }
            val id = nativeId ?: globalId
            require(UUID.fromString(id).toString() == id) { "invalid_password_identity" }
            val before = vault.getObjectSummary(id)
            val candidate = before?.let { vault.getObject(it.collectionId, id)?.payloadJson }
            val staging = candidate?.let { takagi.ru.monica.lansync.ExactJson.objectValue(it).optBoolean("device_sync_staging") && takagi.ru.monica.lansync.ExactJson.objectValue(it).optString("device_sync_record_id") == id } == true
            require(before == null || (before.objectTypeId in takagi.ru.monica.lansync.DeviceVaultShape.types && before.payloadSchemaVersion == 1u)) { "password_identity_collision" }
            if (nativeId == null && before != null && !staging) return@run null
            val previousGuard = deviceSyncGuard(vault, id)
            if (!staging && previousGuard != expectedGuard.orEmpty()) return@run null
            val scope = "mdbx:$databaseId"
            if (before == null && deleted && !retainedTrash) return@run takagi.ru.monica.lansync.DevicePasswordSnapshot("", globalId, scope, "", true, takagi.ru.monica.lansync.ExactJson.objectValue())
            val existing = if(staging) null else candidate
            if (before != null && candidate == null) return@run null
            if (existing != null) {
                val source = if (before?.objectTypeId in listOf("login", "ssh-key")) takagi.ru.monica.lansync.DevicePasswordShape.nativePayload(takagi.ru.monica.lansync.ExactJson.objectValue(existing)) else takagi.ru.monica.lansync.ExactJson.objectValue(existing)
                require(!source.optBoolean("bitwarden_mode") && !source.optBoolean("keepass_mode")) { "password_source_unavailable" }
            }
            if (deleted && !retainedTrash) {
                val previous = requireNotNull(before)
                val empty = takagi.ru.monica.lansync.ExactJson.objectValue().put("kind",if(previous.objectTypeId in listOf("login","ssh-key")) "password" else previous.objectTypeId)
                    .put("password_plain","").put("item_data","").put("deleted_at",0).put("monica_entry_id",id)
                if(previous.objectTypeId == "passkey" && existing != null) takagi.ru.monica.lansync.ExactJson.objectValue(existing).let { old ->
                    empty.put("credential_id",old.optString("credential_id")).put("rp_id",old.optString("rp_id"))
                }
                val commands = mutableListOf<MdbxWriteCommand>()
                if(previous.deleted) commands += MdbxWriteCommand.RestoreEntry(id,previous.collectionId)
                commands += MdbxWriteCommand.UpdateEntry(id,previous.collectionId,previous.objectTypeId,previous.title,empty.toString())
                vault.listObjectLabelAssignments(id).filterNot { it.deleted }.forEach { commands += MdbxWriteCommand.RemoveObjectLabelAssignment(it.assignmentId) }
                vault.listObjectRelationsFrom(id,null).filterNot { it.deleted }.forEach { commands += MdbxWriteCommand.DeleteObjectRelation(it.relationId) }
                commands += MdbxWriteCommand.DeleteEntry(id,previous.collectionId)
                val removals = vault.listAttachments(previous.collectionId,id).filterNot { it.deleted }.map { MdbxAttachmentBatchCommand.Delete(it.attachmentId) }
                mutation.execute("device-vault-purge",commands,removals)
            } else {
                val root = Mdbx2VaultSessionExecutor.rootProjectId(vault.info().vaultId)
                val projects = vault.listAllProjects()
                val folder = data.getString("folder")
                val path = data.optJSONArray("folder_path")
                val folders = if(path != null && path.length() > 0) deviceSyncFolderCommands(vault, path, mutation = mutation) else emptyList()
                val projectId = if(path != null && path.length() > 0) path.getJSONObject(path.length()-1).getString("id") else if (folder.isEmpty()) root else projects.firstOrNull { it.title == folder }?.collectionId
                    ?: UUID.nameUUIDFromBytes("device-folder:$root:$folder".toByteArray()).toString()
                val payload = takagi.ru.monica.lansync.DeviceVaultShape.applyNative(data, existing, id, projectId.takeUnless { it == root })
                if (data.getString("entry_type") == "passkey" && before?.objectTypeId == "passkey" && existing != null)
                    takagi.ru.monica.lansync.DevicePasskeyShape.withRecord(
                        "native_${databaseId}_${sha256Hex(id.toByteArray()).take(12)}", before.title) {
                        takagi.ru.monica.lansync.DevicePasskeyShape.retainNativeKey(appContext, payload, takagi.ru.monica.lansync.ExactJson.objectValue(existing))
                        payload
                    }
                val commands = buildList {
                    addAll(folders)
                    if (folders.isEmpty() && vault.getCollectionSummary(root) == null) add(MdbxWriteCommand.CreateProject(root, Mdbx2VaultSessionExecutor.ROOT_PROJECT_TITLE))
                    if ((path == null || path.length() == 0) && projectId != root && projects.none { it.collectionId == projectId }) add(MdbxWriteCommand.CreateProjectWithParent(projectId, folder, root))
                    if (before == null) add(MdbxWriteCommand.CreateEntry(id, projectId, data.getString("entry_type"), data.getString("title"), payload.toString()))
                    else {
                        if (before.deleted) add(MdbxWriteCommand.RestoreEntry(id, before.collectionId))
                        if (before.collectionId != projectId) add(MdbxWriteCommand.MoveEntry(id, before.collectionId, projectId))
                        add(MdbxWriteCommand.UpdateEntry(id, projectId, data.getString("entry_type"), data.getString("title"), payload.toString()))
                    }
                }
                val writes = mutableListOf<MdbxAttachmentBatchCommand>()
                val buffers = mutableListOf<ByteArray>()
                var materialized = takagi.ru.monica.lansync.ExactJson.objectValue(payload.toString())
                data.optJSONArray("relations")?.let { materialized.put("device_sync_pending_relations",it) }
                try {
                data.optJSONArray("assets")?.let { descriptors ->
                    val attached = if(before == null) emptyList() else vault.listAttachments(before.collectionId, id).filterNot { it.deleted }
                    val keep = mutableSetOf<String>(); val stored = takagi.ru.monica.lansync.ExactJson.arrayValue(); val imageMap = takagi.ru.monica.lansync.ExactJson.objectValue()
                    require(descriptors.length() <= 64) { "asset_limit" }
                    var totalBytes = 0L
                    for(index in 0 until descriptors.length()) {
                        val descriptor = descriptors.getJSONObject(index)
                        val hash = descriptor.getString("id")
                        val name = descriptor.getString("file_name")
                        val attachment = attached.firstOrNull { it.attachmentId !in keep && it.contentHash == hash && it.fileName == name }
                        val attachmentId = attachment?.attachmentId ?: mutation.id("object-asset:$index")
                        var bytes: ByteArray? = null
                        if(attachment == null || descriptor.optBoolean("image") || descriptor.optBoolean("icon")) {
                            bytes = (assetReader ?: throw IllegalStateException("asset_unavailable"))(descriptor)
                            buffers += bytes
                            takagi.ru.monica.lansync.DeviceMetadataAssets.validate(descriptor, bytes)
                            totalBytes += bytes.size
                            require(totalBytes <= MAX_ATTACHMENT_BYTES) { "asset_limit" }
                        }
                        if(attachment == null) writes += MdbxAttachmentBatchCommand.Create(attachmentId, projectId, id, name, descriptor.optString("media_type", DEFAULT_MIME_TYPE), bytes!!)
                        val localPath = if(descriptor.optBoolean("icon")) takagi.ru.monica.lansync.DeviceVaultShape.saveIcon(appContext,bytes!!,hash).also { imageMap.put(hash,it) }
                            else if(descriptor.optBoolean("image")) takagi.ru.monica.util.ImageManager(appContext).saveImageBytes(bytes!!, "device-sync-$hash")
                            ?.also { imageMap.put(hash,it) } ?: error("invalid_asset") else "mdbx:$attachmentId"
                        keep += attachmentId
                        stored.put(takagi.ru.monica.lansync.ExactJson.objectValue(descriptor.toString()).put("local_id", attachmentId))
                        takagi.ru.monica.lansync.DeviceVaultShape.remapAssetPath(materialized,"device-asset:$hash",localPath)
                    }
                    attached.filter { it.attachmentId !in keep }.forEach { writes += MdbxAttachmentBatchCommand.Delete(it.attachmentId) }
                    materialized.put("device_sync_assets", stored).put("device_sync_images", imageMap)
                }
                val finalCommands = commands.map { command -> when(command) {
                    is MdbxWriteCommand.CreateEntry -> MdbxWriteCommand.CreateEntry(id, projectId, data.getString("entry_type"), data.getString("title"), materialized.toString())
                    is MdbxWriteCommand.UpdateEntry -> MdbxWriteCommand.UpdateEntry(id, projectId, data.getString("entry_type"), data.getString("title"), materialized.toString())
                    else -> command
                } }.toMutableList()
                data.optJSONArray("labels")?.let { labels ->
                    if(before != null) vault.listObjectLabelAssignments(id).filterNot { it.deleted }.forEach { finalCommands += MdbxWriteCommand.RemoveObjectLabelAssignment(it.assignmentId) }
                    for(index in 0 until labels.length()) {
                        val label = labels.getJSONObject(index); val labelId = mutation.id("object-label:$index")
                        finalCommands += MdbxWriteCommand.CreateObjectLabel(labelId, projectId, label.getString("name"), label.getString("payload"), label.getLong("version").toUInt())
                        finalCommands += MdbxWriteCommand.AssignObjectLabel(mutation.id("object-assignment:$index"), id, labelId)
                    }
                }
                if(retainedTrash) finalCommands += MdbxWriteCommand.DeleteEntry(id, projectId)
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                if(deviceSyncGuard(vault,id) != previousGuard) return@run null
                mutation.execute("device-vault-apply", finalCommands, writes)
                } finally { buffers.forEach { it.fill(0) } }
            }
            takagi.ru.monica.lansync.DevicePasswordSnapshot("mdbx:$databaseId:$id", globalId, scope, deviceSyncGuard(vault, id), deleted, data)
        }

    private fun deviceSyncLabels(vault: uniffi.mdbx_ffi.MdbxVault, id: String): JSONArray {
        val labels = vault.listObjectLabelAssignments(id).filterNot { it.deleted }.mapNotNull { assignment ->
            val label = vault.revealObjectLabelWithLimits(assignment.labelId, uniffi.mdbx_ffi.MdbxObjectMetadataDisclosureLimits(1024uL*1024uL)).label
                ?: error("unsupported_vault_content")
            if(label.deleted) null else takagi.ru.monica.lansync.ExactJson.objectValue().put("name",label.name).put("payload",label.payloadJson).put("version",label.payloadSchemaVersion.toLong())
        }
        return takagi.ru.monica.lansync.ExactJson.arrayValue(labels.sortedBy { it.toString() })
    }
    private fun deviceSyncRelations(vault: uniffi.mdbx_ffi.MdbxVault, id: String): JSONArray = takagi.ru.monica.lansync.ExactJson.arrayValue(vault.listObjectRelationsFrom(id,null).filterNot { it.deleted }
        .map { r -> takagi.ru.monica.lansync.ExactJson.objectValue().put("target",r.targetObjectId).put("kind",r.relationKind).put("payload",r.payloadJson).put("version",r.payloadSchemaVersion.toLong()) }.sortedBy { it.toString() })

    internal suspend fun deviceSyncRelationTargets(databaseId: Long): List<String> = deviceSyncPasswords(databaseId)
        .flatMap { snapshot -> val list = snapshot.data.optJSONArray("relations") ?: takagi.ru.monica.lansync.ExactJson.arrayValue(); (0 until list.length()).map { list.getJSONObject(it).getString("target") } }.distinct()
    internal suspend fun deviceSyncObjectExists(databaseId: Long,id: String): Boolean = sessions.withNativeReadVault(databaseId) { _,vault -> vault.getObjectSummary(id) != null }
    internal suspend fun resolveDeviceSyncRelations(databaseId: Long, targets: Map<String,String> = emptyMap()) {
        val pending = sessions.withNativeReadVault(databaseId) { source, vault ->
            requireMdbxAppReplicaAllowed(source)
            readMdbxNativeBrowser(vault).objects.values.map { it.id to it.revision }
        }
        for ((id, head) in pending) {
            // Re-read the payload inside the guarded planning lease. The input hash binds
            // the mapping; an acknowledged retry observes the cleared pending marker.
            val request = MdbxOperationJournal.digest("relations:$id:$head:" + takagi.ru.monica.lansync.ExactJson.objectValue().apply {
                targets.toSortedMap().forEach { (key,value) -> put(key,value) }
            }.toString())
            deviceSyncWriter.run(databaseId, request, id, recover = { _, _ -> Unit }) { source, vault, mutation ->
                requireMdbxAppReplicaAllowed(source)
                val item = vault.getObjectSummary(id) ?: return@run
                val stored = vault.getObject(item.collectionId,id) ?: return@run
                val payload = takagi.ru.monica.lansync.ExactJson.objectValue(stored.payloadJson)
                val desired = payload.optJSONArray("device_sync_pending_relations") ?: return@run
                val commands = mutableListOf<MdbxWriteCommand>()
                vault.listObjectRelationsFrom(id,null).filterNot { it.deleted }.forEach { commands += MdbxWriteCommand.DeleteObjectRelation(it.relationId) }
                for(index in 0 until desired.length()) {
                    val relation = desired.getJSONObject(index)
                    val target = targets[relation.getString("target")] ?: relation.getString("target")
                    check(vault.getObjectSummary(target) != null) { "reference_unavailable" }
                    commands += MdbxWriteCommand.CreateObjectRelation(mutation.id("relation:$index"),id,target,
                        relation.getString("kind"),relation.getString("payload"),relation.getLong("version").toUInt())
                }
                payload.remove("device_sync_pending_relations")
                if(item.deleted) commands.add(0,MdbxWriteCommand.RestoreEntry(id,item.collectionId))
                commands += MdbxWriteCommand.UpdateEntry(id,item.collectionId,item.objectTypeId,item.title,payload.toString())
                if(item.deleted) commands += MdbxWriteCommand.DeleteEntry(id,item.collectionId)
                mutation.execute("device-vault-relations",commands,emptyList())
            }
        }
    }
    private fun deviceSyncFolderGuard(vault: uniffi.mdbx_ffi.MdbxVault, id: String): String =
        takagi.ru.monica.lansync.DeviceNativeFolderMetadata(vault,id,0).guard()
    private fun deviceSyncGuard(vault: uniffi.mdbx_ffi.MdbxVault, id: String): String {
        val current = vault.getObjectSummary(id) ?: return ""
        val attachments = takagi.ru.monica.lansync.ExactJson.arrayValue(vault.listAttachments(current.collectionId,id).sortedBy { it.attachmentId }.map { a ->
            takagi.ru.monica.lansync.ExactJson.objectValue().put("id",a.attachmentId).put("hash",a.contentHash).put("deleted",a.deleted).put("name",a.fileName).put("media",a.mediaType) })
        val labels = takagi.ru.monica.lansync.ExactJson.arrayValue(vault.listObjectLabelAssignments(id).filterNot { it.deleted }.sortedBy { it.assignmentId }.map { a ->
            takagi.ru.monica.lansync.ExactJson.objectValue().put("id",a.assignmentId).put("label",a.labelId).put("head",vault.getObjectLabelSummary(a.labelId)?.headCommitId) })
        return sha256Hex(takagi.ru.monica.lansync.ExactJson.objectValue().put("head",current.headCommitId).put("attachments",attachments).put("labels",labels).put("relations",deviceSyncRelations(vault,id)).toString().toByteArray())
    }

    private fun deviceSyncFolderTitle(vault: uniffi.mdbx_ffi.MdbxVault,id: String,title: String): String {
        val marker = vault.listObjectLabels(id).filterNot { it.deleted }.mapNotNull { runCatching { takagi.ru.monica.lansync.ExactJson.objectValue(it.payloadJson) }.getOrNull() }
            .firstOrNull { it.optString("kind") == "monica-device-folder-title-v2" && it.optString("local_title") == title }
        return marker?.getString("logical_title") ?: title
    }
    private fun deviceSyncFolderPath(id: String, projects: List<uniffi.mdbx_ffi.MdbxCollectionSummary>, root: String,logicalTitles: Map<String,String>): JSONArray {
        val path = mutableListOf<JSONObject>(); val seen = mutableSetOf<String>(); var current = projects.firstOrNull { it.collectionId == id }
        while(current != null && current.collectionId != root) {
            require(seen.add(current.collectionId) && path.size < 128) { "invalid_folder" }
            path += takagi.ru.monica.lansync.ExactJson.objectValue().put("id", current.collectionId).put("title", logicalTitles[current.collectionId] ?: current.title).put("parent", current.groupId?.takeUnless { it == root } ?: JSONObject.NULL)
            current = projects.firstOrNull { it.collectionId == current?.groupId }
        }
        return takagi.ru.monica.lansync.ExactJson.arrayValue(path.asReversed())
    }
    private fun deviceSyncFolderCommands(vault: uniffi.mdbx_ffi.MdbxVault, path: JSONArray, updateId: String? = null, mutation: takagi.ru.monica.lansync.DeviceNativeMutation): List<MdbxWriteCommand> {
        val result = mutableListOf<MdbxWriteCommand>()
        require(path.length() <= 128) { "invalid_folder" }
        val root = Mdbx2VaultSessionExecutor.rootProjectId(vault.info().vaultId)
        val occupied = vault.listAllProjects(includeDeleted=true).filterNot { it.deleted }.associate {
            (it.groupId ?: root) to it.title.lowercase(java.util.Locale.ROOT) to it.collectionId }.toMutableMap()
        if(vault.getCollectionSummary(root) == null) result += MdbxWriteCommand.CreateProject(root, Mdbx2VaultSessionExecutor.ROOT_PROJECT_TITLE)
        val seen = mutableSetOf<String>()
        for(index in 0 until path.length()) {
            val node = path.getJSONObject(index); val id = node.getString("id"); val logicalTitle = node.getString("title"); var title=logicalTitle
            val parent = node.optString("parent").takeUnless { it.isBlank() || it == "null" } ?: root
            require(UUID.fromString(id).toString() == id && UUID.fromString(parent).toString() == parent && id != parent && seen.add(id) && title.length <= 4096) { "invalid_folder" }
            val current = vault.getCollectionSummary(id)
            val other=occupied[parent to title.lowercase(java.util.Locale.ROOT)]
            if(other!=null && other!=id) {
                title=logicalTitle.take(4080)+" ["+id.take(8)+"]"
                if(occupied[parent to title.lowercase(java.util.Locale.ROOT)]?.let { it!=id } == true) title=logicalTitle.take(4050)+" [$id]"
            }
            if(current==null || id==updateId) occupied[parent to title.lowercase(java.util.Locale.ROOT)]=id
            val commands = buildList {
                if(current == null) add(MdbxWriteCommand.CreateProjectWithParent(id, title, parent))
                else if(id == updateId) {
                    if(current.deleted) add(MdbxWriteCommand.RestoreProject(id, parent))
                    if(current.title != title) add(MdbxWriteCommand.RenameProject(id, title))
                    if(current.groupId != parent) add(MdbxWriteCommand.MoveProject(id, parent))
                }
            }
            result += commands
            if((current==null || id==updateId) && title!=logicalTitle) {
                val payload=JSONObject().put("kind","monica-device-folder-title-v2").put("logical_title",logicalTitle).put("local_title",title).toString()
                val marker=if(current==null) null else vault.listObjectLabels(id).firstOrNull { !it.deleted && JSONObject(it.payloadJson).optString("kind")=="monica-device-folder-title-v2" }
                if(marker==null) result+=MdbxWriteCommand.CreateObjectLabel(mutation.id("folder-title:$id"),id,"monica-device-folder-title-v2",payload,1u)
                else if(marker.payloadJson!=payload) result+=MdbxWriteCommand.UpdateObjectLabel(marker.labelId,marker.name,payload,1u)
            }
        }
        return result
    }

    internal suspend fun readDeviceSyncAsset(asset: takagi.ru.monica.lansync.DeviceVaultAsset): ByteArray =
        sessions.withNativeReadVault(asset.databaseId) { _, vault ->
            require(asset.size in 0..MAX_ATTACHMENT_BYTES) { "asset_limit" }
            vault.readAttachmentContent(asset.nativeId, MAX_ATTACHMENT_BYTES.toULong()).also { bytes ->
                if(bytes.size.toLong() != asset.size || sha256Hex(bytes) != asset.id) { bytes.fill(0); error("invalid_asset") }
            }
        }

    internal val managerBatch by lazy { MdbxNativeManagerBatch(appContext, securityManager, sessions) }

    internal suspend fun managerCapture(databaseId: Long, id: String): MdbxManagerObject =
        sessions.withNativeReadVault(databaseId, MdbxTigaScope(MdbxTigaScopeType.ENTRY, id)) { database, vault ->
            requireMdbxAppReplicaAllowed(database)
            captureMdbxManagerObject(vault, id).copy(sourceIdentity = MdbxOperationJournal.source(database))
        }

    internal suspend fun managerCopy(databaseId: Long, value: MdbxManagerObject, folder: String?, groups: MutableMap<String, String> = mutableMapOf()): String {
        val journal = MdbxOperationJournal(appContext, securityManager, "manager")
        val authorize = sessions.userWriteAuthorization(databaseId)
        return journal.withLock(databaseId) {
            authorize()
            sessions.flushExternalWorkingCopy(databaseId, onlyIfPending = true)
            val hash = MdbxOperationJournal.digest(listOf(value.summary.toString(), value.payload, folder.orEmpty(), value.retainIdentity.toString(),
                value.assets.map { listOf(it.name, it.mime, sha256Hex(it.content)) }.toString(),
                value.labels.toString()).toString())
            var completed: String? = null
            val result = sessions.withMutatingVault(databaseId) { database, vault ->
                authorize(); requireMdbxAppReplicaAllowed(database)
                val source = MdbxOperationJournal.source(database)
                val revision = vault.getVaultRevision()
                var previous = journal.readForWrite(databaseId)
                previous?.let {
                    check(it.source == source && it.vaultId == revision.vaultId) {
                        "A previous MDBX copy is unresolved; retry that operation first"
                    }
                    it.targets.filter { target -> target.kind.startsWith("group:") }.forEach { group ->
                        groups[group.kind.removePrefix("group:")] = group.objectId
                    }
                    val committed = vault.getOperationReceipt(it.operationId) != null
                    if (it.requestHash != hash && committed) {
                        // Publication was retried above. A different user action can proceed
                        // after retaining the prior committed copy and its history.
                        journal.complete(databaseId, it.operationId)
                        previous = null
                    } else if (committed) {
                        completed = it.operationId
                        return@withMutatingVault it.targets.first { target -> target.kind == "manager" }.objectId
                    } else {
                        check(it.requestHash == hash) { "A previous MDBX copy is unresolved; retry that operation first" }
                        check(it.revisionHash == MdbxOperationJournal.digest(revision.toString()))
                        it.targets.filter { target -> target.kind.startsWith("group:") }.forEach { group ->
                            groups[group.kind.removePrefix("group:")] = group.objectId
                        }
                    }
                }
                val operationId = previous?.operationId ?: UUID.randomUUID().toString()
                val objectId = managerCopyIdentity(revision.vaultId, value, operationId)
                val group = (Json.parseToJsonElement(value.payload) as? JsonObject)?.get("password_group_id")
                    ?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() && it != "null" }
                group?.let { groups.getOrPut(it) { UUID.nameUUIDFromBytes("manager-group:$operationId:$it".toByteArray()).toString() } }
                val pending = previous ?: MdbxOperationJournal.Pending(source, revision.vaultId, hash, operationId,
                    listOf(MdbxOperationJournal.Target("manager", 0, objectId)) + listOfNotNull(group?.let {
                        MdbxOperationJournal.Target("group:$it", 0, groups.getValue(it)) }),
                    MdbxOperationJournal.digest(revision.toString()), hash)
                val plan = prepareMdbxManagerCopy(vault, value, folder, groups, operationId, revision)
                if (previous == null) journal.writePrepared(databaseId, pending)
                journal.commit(databaseId, pending, previous == null, authorize) {
                    commitMdbxManagerCopy(vault, plan, operationId)
                }.also { authorize(); completed = operationId }
            }
            // A publication failure leaves the exact native operation identity recoverable.
            sessions.flushExternalWorkingCopy(databaseId, onlyIfPending = true)
            authorize()
            check(completed != null)
            sessions.withNativeReadVault(databaseId) { _, vault ->
                authorize()
                val pending = checkNotNull(journal.read(databaseId))
                check(pending.operationId == completed)
                MdbxSourceLease.active()!!.verifyPending(pending)
                val plan = prepareMdbxManagerCopy(vault, value, folder, groups, pending.operationId, verifyExisting = true)
                verifyMdbxManagerObject(vault, result, plan.expected, plan.target)
                val digest = mdbxManagerResultDigest(vault, result)
                authorize()
                journal.write(databaseId, pending.copy(verifiedTargets = mapOf(result to digest)))
            }
            result
        }
    }

    internal suspend fun managerVerifyCopy(databaseId: Long, objectId: String, source: MdbxManagerObject,
        folder: String?, groups: MutableMap<String, String>) {
        val journal = MdbxOperationJournal(appContext, securityManager, "manager")
        journal.withLock(databaseId) {
            val pending = requireNotNull(journal.readForWrite(databaseId))
            check(pending.targets.any { it.kind == "manager" && it.objectId == objectId })
            sessions.withNativeReadVault(databaseId) { database, vault ->
                requireMdbxAppReplicaAllowed(database)
                check(pending.source == MdbxOperationJournal.source(database))
                val plan = prepareMdbxManagerCopy(vault, source, folder, groups, pending.operationId, verifyExisting = true)
                verifyMdbxManagerObject(vault, objectId, plan.expected, plan.target)
            }
        }
    }

    internal suspend fun managerCompleteCopy(databaseId: Long, objectId: String) {
        val authorize = sessions.userWriteAuthorization(databaseId)
        val journal = MdbxOperationJournal(appContext, securityManager, "manager")
        journal.withLock(databaseId) {
            val pending = checkNotNull(journal.read(databaseId))
            check(pending.targets.any { it.kind == "manager" && it.objectId == objectId })
            journal.finish(sessions, databaseId, pending.operationId, authorize) { _, vault, current ->
                check(current.verifiedTargets[objectId] == mdbxManagerResultDigest(vault, objectId)) {
                    "Copied result changed or requires verification; recovery retained"
                }
            }
        }
    }

    internal suspend fun managerMove(databaseId: Long, value: MdbxNativeObjectSummary, folder: String?,
        onSourceCommitted: () -> Unit = {}) {
        managerBatch.move(databaseId, listOf(value), folder, onSourceCommitted)
    }

    internal suspend fun managerDeleteVerifiedSource(databaseId: Long, value: MdbxManagerObject,
        onSourceCommitted: () -> Unit = {}) {
        val hash = MdbxOperationJournal.digest(value.summary.toString() + value.payload)
        journaledMdbxWrite(appContext, securityManager, sessions, databaseId, "manager-delete",
            value.summary.id, hash, onCommitted = onSourceCommitted) { vault, _ ->
            check(takagi.ru.monica.security.SessionManager.isUnlocked.value) { "The vault is locked; both copies were retained." }
            check(vault.getObjectSummary(value.summary.id)?.nativeBrowserSummary() == value.summary) {
                "The source changed while copying. Both copies were retained."
            }
            verifyMdbxManagerObject(vault, value.summary.id, value, value.summary.collectionId)
            MdbxNativeMutationPlan(listOf(
                MdbxWriteCommand.DeleteEntry(value.summary.id, value.summary.collectionId),
            ))
        }
    }

    internal suspend fun managerFolderProfile(databaseId: Long, id: String) =
        sessions.withNativeReadVault(databaseId) { _, vault -> vault.getCollectionProfile(id) }

    internal suspend fun managerDeleteTree(databaseId: Long, folderId: String, expectedHead: String) {
        sessions.withUserMutatingVault(databaseId) { _, vault ->
            val revision = vault.getVaultRevision()
            check(takagi.ru.monica.security.SessionManager.isUnlocked.value) { "The vault is locked; both copies were retained." }
            val branches = vault.listBranches()
            val head = branches.firstOrNull { it.branchName.equals("main", true) }?.headCommitId ?: branches.maxByOrNull { it.updatedAt }?.headCommitId
            check(head == expectedHead) { "The source changed while copying. Both copies were retained." }
            val browser = readMdbxNativeBrowser(vault)
            val root = browser.nodes.single { it.id == folderId && it.type == MdbxStructureNodeType.FOLDER }
            val tree = databaseManagerDescendants(browser.nodes, root)
            val commands = tree.filter { it.type == MdbxStructureNodeType.ENTRY }.map {
                val value = browser.objects.getValue(it.id)
                MdbxWriteCommand.DeleteEntry(value.id, value.collectionId)
            } + tree.filter { it.type == MdbxStructureNodeType.FOLDER }.asReversed().map { MdbxWriteCommand.DeleteProject(it.id) }
            vault.commitNativeOperation(revision, "manager-move-tree", commands)
            markPendingUpload(databaseId)
        }
    }

    internal suspend fun managerDeleteSelection(databaseId: Long, ids: Set<String>, expectedHead: String) {
        require(ids.isNotEmpty())
        sessions.withUserMutatingVault(databaseId) { _, vault ->
            val revision = vault.getVaultRevision()
            check(takagi.ru.monica.security.SessionManager.isUnlocked.value) { "The vault is locked." }
            val branches = vault.listBranches()
            val head = branches.firstOrNull { it.branchName.equals("main", true) }?.headCommitId ?: branches.maxByOrNull { it.updatedAt }?.headCommitId
            check(head == expectedHead) { "The source changed. Refresh and select again." }
            val browser = readMdbxNativeBrowser(vault)
            val tree = databaseManagerSelectionRoots(browser.nodes, ids)
                .flatMap { databaseManagerDescendants(browser.nodes, it) }.distinctBy { it.id }
            val commands = tree.filter { it.type == MdbxStructureNodeType.ENTRY }.map {
                val value = browser.objects.getValue(it.id)
                MdbxWriteCommand.DeleteEntry(value.id, value.collectionId)
            } + tree.filter { it.type == MdbxStructureNodeType.FOLDER }.asReversed().map { MdbxWriteCommand.DeleteProject(it.id) }
            vault.commitNativeOperation(revision, "manager-delete-selection", commands)
            markPendingUpload(databaseId)
        }
    }

    internal suspend fun managerSetFolderProfile(databaseId: Long, id: String, profile: uniffi.mdbx_ffi.MdbxCollectionProfile) {
        sessions.withUserMutatingVault(databaseId) { _, vault ->
            MdbxSourceLease.active()!!.beforeWrite()
            vault.setCollectionProfile(id, profile.collectionTypeId, profile.payload, profile.payloadSchemaVersion,
                profile.allowedObjectTypeIds, profile.requiredCapabilityIds)
            markPendingUpload(databaseId)
        }
    }

    internal suspend fun nativeObject(databaseId: Long, entryId: String): MdbxNativeObjectDetail =
        sessions.withNativeReadVault(databaseId,
            uniffi.mdbx_ffi.MdbxTigaScope(uniffi.mdbx_ffi.MdbxTigaScopeType.ENTRY, entryId)) { _, vault ->
            readMdbxNativeObject(vault, entryId)
        }

    internal suspend fun renameNativeObject(databaseId: Long, expected: MdbxNativeObjectSummary, title: String) {
        sessions.withUserMutatingVault(databaseId) { _, vault ->
            renameMdbxNativeObject(vault, expected, title)
            if (title != expected.title) markPendingUpload(databaseId)
        }
    }

    internal suspend fun readUnknownEntry(databaseId: Long, entryId: String): MdbxStoredVaultEntry =
        sessions.withNativeReadVault(databaseId,
            uniffi.mdbx_ffi.MdbxTigaScope(uniffi.mdbx_ffi.MdbxTigaScopeType.ENTRY, entryId)) { database, vault ->
            requireMdbxAppReplicaAllowed(database)
            val record = vault.revealObjectWithLimits(entryId,
                uniffi.mdbx_ffi.MdbxObjectDisclosureLimits(4uL * 1024uL * 1024uL)).`object`
                ?: error("MDBX object disclosure was not authorized")
            check(!record.deleted && MdbxUnknownEntry.isUnknown(record.objectTypeId))
            MdbxStoredVaultEntry(entryId, record.objectTypeId, record.title, record.payloadJson, false, record.collectionId)
        }

    override suspend fun countActiveEntries(databaseId: Long): Long =
        sessions.withNativeReadVault(databaseId) { _, vault ->
            vault.diagnosticsSummary().entryCount.toLong()
        }

    private fun projectionRevision(source: LocalMdbxDatabase, vault: MdbxVault): MdbxProjectionRevisionGate.Revision {
        requireMdbxAppReplicaAllowed(source)
        val revision = vault.getVaultRevision()
        return MdbxProjectionRevisionGate.Revision(
            MdbxOperationJournal.source(source), revision.vaultId, MdbxPasswordGroupIndex.epoch(),
            revision.branches.associate { it.branchId to it.headCommitId }
        )
    }

    internal suspend fun projectionRevision(databaseId: Long) =
        sessions.withNativeReadVault(databaseId) { source, vault -> projectionRevision(source, vault) }

    /** Scan authenticated summaries first. A partial set must never enter orphan handling. */
    internal suspend fun readLoginDelta(
        databaseId: Long,
        revision: MdbxProjectionRevisionGate.Revision,
        previous: Map<String, MdbxProjectionRevisionGate.Login>,
    ): List<MdbxStoredVaultEntry>? = sessions.withNativeReadVault(databaseId) { source, vault ->
        if (projectionRevision(source, vault) != revision) return@withNativeReadVault null
        if (vault.listAllDeletedObjectSummaries(null, 1u, null).items.isNotEmpty()) return@withNativeReadVault null
        val seen = HashSet<String>()
        val changed = mutableListOf<uniffi.mdbx_ffi.MdbxObjectSummary>()
        for (project in vault.listAllProjects()) {
            var cursor: String? = null
            do {
                val page = vault.listObjectSummaries(project.collectionId, null, 200u, cursor)
                for (summary in page.items) {
                    if (summary.deleted || summary.objectTypeId != "login" || summary.payloadSchemaVersion != 1u ||
                        !seen.add(summary.objectId)) return@withNativeReadVault null
                    val old = previous[summary.objectId]
                    if (old?.revision != summary.headCommitId || old.collection != summary.collectionId) changed += summary
                    if (changed.size > 100 || seen.size > MdbxPasswordGroupIndex.MAX_OBJECTS) return@withNativeReadVault null
                }
                cursor = page.nextCursor
            } while (cursor != null)
        }
        if (!seen.containsAll(previous.keys) || changed.size >= seen.size) {
            return@withNativeReadVault null
        }
        val aliases = previous.values.mapTo(mutableSetOf()) { it.alias }
        val entries = changed.map { summary ->
            val record = vault.revealObjectWithLimits(summary.objectId,
                uniffi.mdbx_ffi.MdbxObjectDisclosureLimits(4uL * 1024uL * 1024uL)).`object`
                ?: return@withNativeReadVault null
            if (record.deleted || record.objectTypeId != "login" || record.payloadSchemaVersion != 1u ||
                record.collectionId != summary.collectionId || record.objectId != summary.objectId) return@withNativeReadVault null
            val stored = uniffi.mdbx_ffi.EntryRecord(record.objectId, record.collectionId, record.objectTypeId,
                record.title, record.payloadJson, false).toStoredEntry()
            val old = previous[record.objectId]
            if (old != null && old.alias != stored.entryId) return@withNativeReadVault null
            if (old == null && !aliases.add(stored.entryId)) return@withNativeReadVault null
            if (stored.entryId != record.objectId && (stored.entryId in seen || record.objectId in aliases)) {
                return@withNativeReadVault null
            }
            stored.copy(nativeRef = MdbxNativeReference.from(databaseId, revision.vault, summary).encode())
        }
        check(projectionRevision(source, vault) == revision) { "MDBX changed during incremental read; retry" }
        entries
    }

    override suspend fun readStoredEntries(databaseId: Long): List<MdbxStoredVaultEntry> =
        sessions.withNativeReadVault(databaseId) { database, vault ->
            requireMdbxAppReplicaAllowed(database)
            val revision = vault.getVaultRevision()
            val indexEpoch = MdbxPasswordGroupIndex.epoch()
            val entries = buildList {
                vault.listAllProjects().forEach { project ->
                    val rows = vault.listEntries(project.collectionId, null)
                    if (rows.isNotEmpty()) {
                        val summaries = mutableMapOf<String, uniffi.mdbx_ffi.MdbxObjectSummary>()
                        var cursor: String? = null
                        do {
                            val page = vault.listObjectSummaries(project.collectionId, null, 200u, cursor)
                            page.items.associateByTo(summaries) { it.objectId }
                            cursor = page.nextCursor
                        } while (cursor != null)
                        for (entry in rows) {
                            val summary = summaries[entry.entryId] ?: requireNotNull(vault.getObjectSummary(entry.entryId))
                            val ref = MdbxNativeReference.from(databaseId, revision.vaultId, summary)
                            add(entry.toStoredEntry().copy(nativeRef = ref.encode()))
                        }
                    }
                    vault.listDeletedEntries(project.collectionId, null).forEach { entry ->
                        val summary = requireNotNull(vault.getObjectSummary(entry.entryId))
                        add(entry.toStoredEntry().copy(nativeRef = MdbxNativeReference.from(databaseId, revision.vaultId, summary).encode()))
                    }
                }
            }
            check(vault.getVaultRevision() == revision) { "MDBX changed during projection read; retry" }
            MdbxPasswordGroupIndex.complete(database, revision, entries.filter { !it.deleted && it.entryType == "login" }.map { entry ->
                val ref = requireNotNull(MdbxNativeReference.decode(entry.nativeRef))
                Triple(ref.objectId, ref.schema.toUInt(), entry.payloadJson)
            }, indexEpoch)
            val aliases = entries.groupingBy { it.entryId }.eachCount()
            entries.map { entry -> if (aliases.getValue(entry.entryId) == 1) entry else
                entry.copy(entryId = requireNotNull(MdbxNativeReference.decode(entry.nativeRef)).objectId) }
        }

    override suspend fun readStoredAttachments(databaseId: Long): List<MdbxStoredAttachment> =
        sessions.withNativeReadVault(databaseId) { database, vault ->
            requireMdbxAppReplicaAllowed(database)
            val projects = vault.listAllProjects()
            val logicalEntryIds by lazy(LazyThreadSafetyMode.NONE) {
                projects.asSequence().flatMap { project ->
                    vault.listEntries(project.collectionId, null) +
                        vault.listDeletedEntries(project.collectionId, null)
                }.associate { entry -> entry.entryId to entry.logicalEntryId() }
            }
            buildList {
                projects.forEach { project ->
                    vault.listAttachments(project.collectionId, null)
                        .filterNot { it.deleted }
                        .forEach { attachment ->
                            val plaintext = vault.readAttachmentContent(
                                attachmentId = attachment.attachmentId,
                                maxPlaintextBytes = MAX_ATTACHMENT_BYTES.toULong()
                            )
                            try {
                                val encrypted = attachmentStorage.writeEncrypted(plaintext.inputStream())
                                val encryptedFile = attachmentStorage.absolutePathOf(encrypted.relativePath)
                                var conversionFailure: Throwable? = null
                                try {
                                    val localWrappedCek = attachmentKeyVault.wrap(encrypted.cek)
                                    val portableCek = MdbxAttachmentCekPayload.fromLocalWrappedCek(
                                        wrappedCek = localWrappedCek,
                                        unwrapToBase64 = securityManager::decryptData
                                    )
                                    val blob = encryptedFile.readBytes()
                                    add(
                                        MdbxStoredAttachment(
                                            attachmentId = attachment.attachmentId,
                                            projectId = attachment.projectId,
                                            entryId = attachment.entryId?.let { logicalEntryIds[it] ?: it },
                                            fileName = attachment.fileName,
                                            mimeType = attachment.mediaType ?: DEFAULT_MIME_TYPE,
                                            contentHash = attachment.contentHash,
                                            originalSize = attachment.originalSize.toLong(),
                                            storedSize = blob.size.toLong(),
                                            wrappedCek = portableCek,
                                            createdAtMillis = 0L,
                                            updatedAtMillis = 0L,
                                            deleted = false,
                                            blob = blob
                                        )
                                    )
                                } catch (error: Throwable) {
                                    conversionFailure = error
                                    throw error
                                } finally {
                                    encrypted.cek.fill(0)
                                    deleteTemporaryAttachmentFile(encryptedFile, conversionFailure)
                                }
                            } finally {
                                plaintext.fill(0)
                            }
                        }
                }
            }
        }

    override suspend fun createFolder(databaseId: Long, name: String, parentFolderId: String?): MdbxStoredFolderEntry {
        val authorize = sessions.userWriteAuthorization(databaseId)
        val title = name.trim().takeIf(String::isNotBlank) ?: error("Folder name cannot be empty")
        val journal = MdbxOperationJournal(appContext, securityManager, "folder")
        val requestHash = MdbxOperationJournal.digest(JsonArray(listOf(title, parentFolderId.orEmpty()).map(::JsonPrimitive)).toString())
        return journal.withLock(databaseId) {
            authorize()
            val operation = sessions.withMutatingVault(databaseId) { source, vault ->
                authorize()
                val revision = vault.getVaultRevision()
                val fingerprint = MdbxOperationJournal.source(source)
                var previous = journal.readForWrite(databaseId)
                previous?.let { pending ->
                    MdbxSourceLease.active()!!.verifyPending(pending)
                    if (vault.getOperationReceipt(pending.operationId) != null) {
                        if (pending.requestHash == requestHash) return@withMutatingVault pending
                        journal.complete(databaseId, pending.operationId); previous = null
                    } else check(pending.requestHash == requestHash &&
                        pending.revisionHash == MdbxOperationJournal.digest(revision.toString())) {
                        "Previous folder creation is unresolved; recovery retained"
                    }
                }
                val operationId = previous?.operationId ?: UUID.randomUUID().toString()
                val folderId = previous?.targets?.single()?.objectId
                    ?: UUID.nameUUIDFromBytes("folder:$operationId".toByteArray()).toString()
                val pending = previous ?: MdbxOperationJournal.Pending(fingerprint, revision.vaultId, requestHash,
                    operationId, listOf(MdbxOperationJournal.Target("folder", 0, folderId)),
                    MdbxOperationJournal.digest(revision.toString()), requestHash)
                val root = Mdbx2VaultSessionExecutor.rootProjectId(revision.vaultId)
                val parent = normalizeFolderParentId(parentFolderId, root)
                if (previous == null) journal.writePrepared(databaseId, pending)
                journal.commit(databaseId, pending, previous == null, authorize) {
                    vault.commitNativeOperation(revision, "monica-create-folder",
                        listOf(MdbxWriteCommand.CreateProjectWithParent(folderId, title, parent)), operationId = operationId)
                }
                pending
            }
            journal.finish(sessions, databaseId, operation.operationId, authorize) { _, vault, pending ->
                val root = Mdbx2VaultSessionExecutor.rootProjectId(vault.info().vaultId)
                val folder = listFolderEntries(vault, root).single { it.folderId == pending.targets.single().objectId }
                check(folder.name == title && folder.parentFolderId == normalizeFolderParentId(parentFolderId, root)) {
                    "Created folder changed; recovery retained"
                }
                folder
            }
        }
    }

    override suspend fun listFolders(databaseId: Long): List<MdbxStoredFolderEntry> =
        sessions.withNativeReadVault(databaseId) { _, vault ->
            val rootId = Mdbx2VaultSessionExecutor.rootProjectId(vault.info().vaultId)
            listFolderEntries(vault, rootId)
        }

    override suspend fun renameFolder(
        databaseId: Long,
        folderId: String,
        name: String
    ): MdbxStoredFolderEntry {
        val title = name.trim().takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("Folder name cannot be empty")
        return sessions.withUserMutatingVault(databaseId) { _, vault ->
            val rootId = Mdbx2VaultSessionExecutor.rootProjectId(vault.info().vaultId)
            requireMutableFolderId(folderId, rootId)
            MdbxSourceLease.active()!!.beforeWrite()
            vault.executeWriteOperation(
                operationId = UUID.randomUUID().toString(),
                operationKind = "monica-rename-folder",
                commands = listOf(MdbxWriteCommand.RenameProject(folderId, title))
            )
            markPendingUpload(databaseId)
            listFolderEntries(vault, rootId).first { it.folderId == folderId }
        }
    }

    override suspend fun moveFolder(
        databaseId: Long,
        folderId: String,
        parentFolderId: String?
    ): MdbxStoredFolderEntry = sessions.withUserMutatingVault(databaseId) { _, vault ->
        val rootId = Mdbx2VaultSessionExecutor.rootProjectId(vault.info().vaultId)
        requireMutableFolderId(folderId, rootId)
        val parentProjectId = normalizeFolderParentId(parentFolderId, rootId)
        MdbxSourceLease.active()!!.beforeWrite()
        vault.executeWriteOperation(
            operationId = UUID.randomUUID().toString(),
            operationKind = "monica-move-folder",
            commands = listOf(MdbxWriteCommand.MoveProject(folderId, parentProjectId))
        )
        markPendingUpload(databaseId)
        listFolderEntries(vault, rootId).first { it.folderId == folderId }
    }

    override suspend fun deleteFolder(databaseId: Long, folderId: String) {
        sessions.withUserMutatingVault(databaseId) { _, vault ->
            val rootId = Mdbx2VaultSessionExecutor.rootProjectId(vault.info().vaultId)
            requireMutableFolderId(folderId, rootId)
            MdbxSourceLease.active()!!.beforeWrite()
            vault.executeWriteOperation(
                operationId = UUID.randomUUID().toString(),
                operationKind = "monica-delete-folder",
                commands = listOf(MdbxWriteCommand.DeleteProject(folderId))
            )
            markPendingUpload(databaseId)
        }
    }

    override suspend fun restoreFolder(
        databaseId: Long,
        folderId: String,
        parentFolderId: String?
    ): MdbxStoredFolderEntry = sessions.withUserMutatingVault(databaseId) { _, vault ->
        val rootId = Mdbx2VaultSessionExecutor.rootProjectId(vault.info().vaultId)
        requireMutableFolderId(folderId, rootId)
        val parentProjectId = normalizeFolderParentId(parentFolderId, rootId)
        MdbxSourceLease.active()!!.beforeWrite()
        vault.executeWriteOperation(
            operationId = UUID.randomUUID().toString(),
            operationKind = "monica-restore-folder",
            commands = listOf(MdbxWriteCommand.RestoreProject(folderId, parentProjectId))
        )
        markPendingUpload(databaseId)
        listFolderEntries(vault, rootId).first { it.folderId == folderId }
    }

    internal suspend fun createMigrationFolders(
        databaseId: Long,
        folders: List<MdbxMigrationFolderPlan>
    ): Map<String, String> = sessions.withUserMutatingVault(databaseId) { _, vault ->
        val vaultId = vault.info().vaultId
        val mapping = folders.associate { folder ->
            folder.sourceFolderId to UUID.nameUUIDFromBytes(
                "monica-migration-folder:$vaultId:${folder.sourceFolderId}".toByteArray(Charsets.UTF_8)
            ).toString()
        }
        topologicallySortedFolders(folders).chunked(MIGRATION_BATCH_SIZE).forEach { batch ->
            val commands = batch.flatMap { folder ->
                val targetFolderId = mapping.getValue(folder.sourceFolderId)
                val targetParentId = folder.sourceParentFolderId
                    .normalizedMigrationParentId()
                    ?.let(mapping::getValue)
                val existing = vault.getCollectionSummary(targetFolderId)
                buildList {
                    if (existing == null) {
                        add(
                            MdbxWriteCommand.CreateProjectWithParent(
                                projectId = targetFolderId,
                                title = folder.targetDisplayName,
                                parentProjectId = targetParentId
                            )
                        )
                    } else {
                        if (existing.deleted) {
                            add(MdbxWriteCommand.RestoreProject(targetFolderId, targetParentId))
                        } else if (existing.groupId != targetParentId) {
                            add(MdbxWriteCommand.MoveProject(targetFolderId, targetParentId))
                        }
                        if (existing.title != folder.targetDisplayName) {
                            add(MdbxWriteCommand.RenameProject(targetFolderId, folder.targetDisplayName))
                        }
                    }
                }
            }
            if (commands.isNotEmpty()) {
                vault.executeWriteOperation(
                    operationId = UUID.randomUUID().toString(),
                    operationKind = "monica-migration-folders",
                    commands = commands
                )
                markPendingUpload(databaseId)
            }
        }
        mapping
    }

    internal suspend fun importMigrationEntries(
        databaseId: Long,
        entries: List<MdbxMigrationEntryPlan>,
        targetFolderIds: Map<String, String>
    ) {
        entries.chunked(MIGRATION_BATCH_SIZE).forEach { batch ->
            val mutations = batch.map { plan ->
                val targetFolderId = plan.sourceFolderId?.let(targetFolderIds::get)
                val rewritten = MdbxMigrationEntryMapper.rewrite(plan, targetFolderId)
                EntryMutation(
                    databaseId = databaseId,
                    folderId = targetFolderId,
                    entryId = rewritten.entryId,
                    entryType = rewritten.entryType,
                    title = rewritten.title,
                    payloadJson = rewritten.payloadJson,
                    deleted = rewritten.deleted
                )
            }
            upsertMutations(mutations)
        }
    }

    internal suspend fun importMigrationAttachments(
        databaseId: Long,
        attachments: List<MdbxMigrationAttachmentPlan>,
        onImported: (Int, Int) -> Unit = { _, _ -> }
    ) {
        val authorize = sessions.userWriteAuthorization(databaseId)
        attachments.forEachIndexed { index, plan ->
            val plaintext = readPortableAttachmentPlaintext(plan.attachment)
            try {
                val expectedHash = plan.attachment.contentHash.trim()
                if (expectedHash.isNotEmpty()) {
                    check(sha256Hex(plaintext).equals(expectedHash, ignoreCase = true)) {
                        "Source attachment content hash does not match its metadata"
                    }
                }
                sessions.withMutatingVault(databaseId) { _, vault ->
                    authorize()
                    val vaultId = vault.info().vaultId
                    val physicalParentEntryId = mdbx2PhysicalEntryId(vaultId, plan.parentEntryId)
                    val parent = vault.getObjectSummary(physicalParentEntryId)
                        ?: error("MDBX2 migration attachment parent is missing")
                    val attachmentId = mdbx2PhysicalAttachmentId(vaultId, plan.attachment.attachmentId)
                    val existing = vault.getAttachment(attachmentId)
                    if (existing == null) {
                        authorize(); MdbxSourceLease.active()?.beforeWrite()
                        vault.createAttachmentWithExternalContent(
                            operationId = UUID.randomUUID().toString(),
                            request = MdbxAttachmentCreateRequest(
                                attachmentId = attachmentId,
                                projectId = parent.collectionId,
                                entryId = physicalParentEntryId,
                                fileName = plan.attachment.fileName,
                                mediaType = plan.attachment.mimeType.ifBlank { DEFAULT_MIME_TYPE }
                            ),
                            content = plaintext,
                            limits = attachmentLimits()
                        )
                    } else {
                        if (
                            existing.fileName != plan.attachment.fileName ||
                            existing.mediaType != plan.attachment.mimeType
                        ) {
                            authorize(); MdbxSourceLease.active()?.beforeWrite()
                            vault.renameAttachment(
                                attachmentId = attachmentId,
                                fileName = plan.attachment.fileName,
                                mediaType = plan.attachment.mimeType.ifBlank { DEFAULT_MIME_TYPE }
                            )
                        }
                        authorize(); MdbxSourceLease.active()?.beforeWrite()
                        vault.replaceAttachmentExternalContent(
                            operationId = UUID.randomUUID().toString(),
                            attachmentId = attachmentId,
                            content = plaintext,
                            limits = attachmentLimits()
                        )
                    }
                }
            } finally {
                plaintext.fill(0)
            }
            onImported(index + 1, attachments.size)
        }
    }

    internal suspend fun verifyMigration(
        databaseId: Long,
        plan: MdbxMigrationPlan,
        targetFolderIds: Map<String, String>
    ): MdbxMigrationVerification {
        val folderErrors = MdbxMigrationVerifier.folderErrors(
            plan = plan,
            targetFolderIds = targetFolderIds,
            actualFolders = listFolders(databaseId)
        )
        check(folderErrors.isEmpty()) { folderErrors.joinToString() }

        val entryErrors = MdbxMigrationVerifier.entryErrors(
            plan = plan,
            targetFolderIds = targetFolderIds,
            actualEntries = readStoredEntries(databaseId)
        )
        check(entryErrors.isEmpty()) { entryErrors.joinToString() }

        val expectedAttachments = plan.attachments.map { attachmentPlan ->
            val plaintext = readPortableAttachmentPlaintext(attachmentPlan.attachment)
            try {
                AttachmentFingerprint(
                    parentEntryId = attachmentPlan.parentEntryId,
                    fileName = attachmentPlan.attachment.fileName,
                    mimeType = attachmentPlan.attachment.mimeType.ifBlank { DEFAULT_MIME_TYPE },
                    size = plaintext.size.toLong(),
                    sha256 = sha256Hex(plaintext)
                )
            } finally {
                plaintext.fill(0)
            }
        }.sortedWith(attachmentFingerprintComparator)
        val actualAttachments = readStoredAttachments(databaseId).map { attachment ->
            val plaintext = readPortableAttachmentPlaintext(attachment)
            try {
                AttachmentFingerprint(
                    parentEntryId = attachment.entryId ?: attachment.projectId,
                    fileName = attachment.fileName,
                    mimeType = attachment.mimeType.ifBlank { DEFAULT_MIME_TYPE },
                    size = plaintext.size.toLong(),
                    sha256 = sha256Hex(plaintext)
                )
            } finally {
                plaintext.fill(0)
                attachment.blob.fill(0)
            }
        }.sortedWith(attachmentFingerprintComparator)
        check(expectedAttachments == actualAttachments) { "Migrated attachment content does not match the source" }

        return MdbxMigrationVerification(
            folderCount = plan.folders.size,
            entryCount = plan.entries.size,
            attachmentCount = plan.attachments.size,
            attachmentBytes = plan.attachmentBytes
        )
    }

    override suspend fun upsertPassword(entry: PasswordEntry) {
        entry.mdbxDatabaseId?.let { requireRoomMirrorAllowed(it) }
        passwordMutation(entry)?.let { upsertMutations(listOf(it)) }
    }

    override suspend fun upsertPasswords(entries: List<PasswordEntry>) {
        entries.mapNotNull { it.mdbxDatabaseId }.distinct().forEach { requireRoomMirrorAllowed(it) }
        upsertMutations(entries.mapNotNull { passwordMutation(it) })
    }

    /** Repair only values this installation can authenticate, preserving the complete native payload. */
    internal suspend fun repairReadablePasswordCiphertexts(
        databaseId: Long,
        projection: List<MdbxStoredVaultEntry>? = null,
        onUnresolved: () -> Unit = {},
    ): Int {
        val database = databaseDao.getDatabaseById(databaseId) ?: error("MDBX database not found")
        // This legacy app-ciphertext repair scans plaintext payloads. Glitter has no
        // app replica and must never enter that path, even before a sync or while locked.
        if (database.tigaModeEnum == MdbxTigaMode.GLITTER ||
            takagi.ru.monica.repository.MdbxClientModePolicy.isEnvelope(database.encryptedPassword)) return 0
        var before: Pair<Long, uniffi.mdbx_ffi.MdbxVaultRevision>? = null
        val candidates = if (database.isRemoteSource() && projection == null) {
            sessions.withNativeReadVault(databaseId) { source, vault ->
                requireMdbxAppReplicaAllowed(source)
                requireMdbxRemoteVaultAllowed(vault)
                val revision = vault.getVaultRevision()
                before = databaseId to revision
                if (before == cleanRemoteRevision) return@withNativeReadVault null
                // Repair only needs live login payloads. Use native IDs so an alias cannot
                // select a different object. Build summaries and the group index at import.
                val logins = vault.listAllProjects().flatMap { project ->
                    vault.listEntries(project.collectionId, "login").filterNot { it.deleted }.map { entry ->
                        MdbxStoredVaultEntry(entry.entryId, entry.entryType, entry.title, entry.payloadJson, false, entry.projectId)
                    }
                }
                check(vault.getVaultRevision() == revision) { "MDBX changed during password repair scan; retry" }
                logins
            } ?: return 0
        } else {
            (projection ?: readStoredEntries(databaseId)).filter { !it.deleted && it.entryType == "login" }
        }
        var clean = true
        var repaired = 0
        for (stored in candidates) {
            val payload = runCatching { Json.parseToJsonElement(stored.payloadJson).jsonObject }.getOrNull()
            if (payload == null) {
                clean = false
                continue
            }
            val original = (payload["password_plain"] as? JsonPrimitive)?.contentOrNull ?: continue
            // New writes explicitly identify password_plain as user content. A password
            // can itself be a valid Monica ciphertext; never "repair" that content.
            if ((payload["monica_password_encoding"] as? JsonPrimitive)?.contentOrNull == "plaintext-v1") continue
            if (!securityManager.looksLikeMonicaCiphertext(original)) continue
            clean = false // Inaccessible legacy values must be retried, even without another edit.
            val plain = runCatching { decryptSensitiveValue(original, "password", 0) }.getOrNull() ?: continue
            if (plain == original) continue
            sessions.withMutatingVault(databaseId) { _, vault ->
                val revision = vault.getVaultRevision()
                val physicalId = mdbx2PhysicalEntryId(vault.info().vaultId, stored.entryId)
                val current = vault.revealObjectWithLimits(physicalId,
                    uniffi.mdbx_ffi.MdbxObjectDisclosureLimits(4uL * 1024uL * 1024uL)).`object`
                    ?: return@withMutatingVault
                // Do not overwrite edits made after the read, or change fields owned by another client.
                if (current.deleted || current.payloadJson != stored.payloadJson) return@withMutatingVault
                val repairedPayload = JsonObject(payload + mapOf("password_plain" to JsonPrimitive(plain), "monica_password_encoding" to JsonPrimitive("plaintext-v1")))
                executeEntryCommandGroups(databaseId, vault, "monica-repair-portable-password",
                    listOf(listOf(MdbxWriteCommand.UpdateEntry(physicalId, current.collectionId,
                        current.objectTypeId, current.title, repairedPayload.toString()))), expectedRevision = revision)
                repaired++
            }
        }
        if (!clean) onUnresolved()
        // The checked revision is immutable. Any intervening edit misses this cache.
        if (clean && before != null) cleanRemoteRevision = before
        return repaired
    }

    internal suspend fun completedImportObjects(databaseId: Long): Set<String> {
        val journal = MdbxOperationJournal(appContext, securityManager, "import")
        return journal.withLock(databaseId) {
            val pending = journal.readForWrite(databaseId) ?: return@withLock emptySet()
            sessions.withNativeReadVault(databaseId) { database, vault ->
                check(pending.source == MdbxOperationJournal.source(database))
                if (vault.getOperationReceipt(pending.operationId) == null) emptySet()
                else pending.targets.mapTo(linkedSetOf()) { mdbx2PhysicalEntryId(vault.info().vaultId, it.objectId) }
            }
        }
    }

    override suspend fun upsertImportBatch(
        databaseId: Long,
        passwords: List<PasswordEntry>,
        secureItems: List<SecureItem>,
        passkeys: List<PasskeyEntry>,
        onCommitted: (Set<String>) -> Unit,
    ) {
        requireRoomMirrorAllowed(databaseId)
        require(passwords.all { it.mdbxDatabaseId == databaseId } &&
            secureItems.all { it.mdbxDatabaseId == databaseId } && passkeys.all { it.mdbxDatabaseId == databaseId })
        if (passwords.isEmpty() && secureItems.isEmpty() && passkeys.isEmpty()) return
        // Keep one unlock, but materialize plaintext payloads only for the current bounded
        // batch. A large vault must not become one giant Kotlin/JNI/Rust allocation.
        val journal = MdbxOperationJournal(appContext, securityManager, "import")
        journal.withLock(databaseId) {
        val session = mdbxAttachmentAuthorization()
        val request = kotlinx.coroutines.currentCoroutineContext()
        fun authorize() { request.ensureActive(); session() }
        sessions.flushExternalWorkingCopy(databaseId, onlyIfPending = true)
        sessions.withMutatingVault(databaseId) { database, vault ->
            authorize()
            val source = MdbxOperationJournal.source(database)
            val limits = defaultWriteOperationLimits()
            val payloadBudget = minOf(mdbx2ImportPayloadBudget(limits), 128uL * 1024uL)
            val pending = mutableListOf<EntryMutation>()
            var pendingBytes = 0L
            suspend fun flush() {
                if (pending.isEmpty()) return
                authorize()
                val revision = vault.getVaultRevision()
                val hash = MdbxOperationJournal.digest(JsonArray(pending.map { mutation ->
                    JsonArray(listOf(mutation.entryId, mutation.entryType, mutation.title, mutation.payloadJson,
                        mutation.folderId.orEmpty(), mutation.deleted.toString()).map(::JsonPrimitive)) }).toString())
                var previous = journal.readForWrite(databaseId)
                previous?.let { prior ->
                    check(prior.source == source && prior.vaultId == revision.vaultId)
                    if (vault.getOperationReceipt(prior.operationId) != null) {
                        if (prior.requestHash == hash) {
                            onCommitted(pending.mapTo(linkedSetOf()) { it.entryId })
                            pending.clear(); pendingBytes = 0L
                            return
                        }
                        journal.complete(databaseId, prior.operationId); previous = null
                    } else check(prior.requestHash == hash && prior.revisionHash == MdbxOperationJournal.digest(revision.toString())) {
                        "A previous import batch is unresolved; retry that import first"
                    }
                }
                // Authorization can change after the import preview or between resumed batches.
                val root = Mdbx2VaultSessionExecutor.rootProjectId(revision.vaultId)
                pending.filter { it.entryType == "login" }.map { it.folderId }.distinct().forEach { folder ->
                    vault.requireReadablePasswordDestination(root, folder)
                }
                val intent = previous ?: MdbxOperationJournal.Pending(source, revision.vaultId, hash, UUID.randomUUID().toString(),
                    pending.map { MdbxOperationJournal.Target("import", 0, it.entryId) }, MdbxOperationJournal.digest(revision.toString()), hash)
                if (previous == null) journal.writePrepared(databaseId, intent)
                try {
                    authorize()
                    journal.markEntered(databaseId, intent.operationId)
                    upsertMutationsInVault(databaseId, vault, pending, onCommitted,
                        useDefaultBatchLimits = false, operationId = intent.operationId)
                } catch (rejected: MdbxImportRejectedException) {
                    journal.complete(databaseId, intent.operationId); throw rejected
                } catch (rejected: MdbxNativeWriteNotApplied) {
                    journal.complete(databaseId, intent.operationId); throw rejected
                } catch (conflict: uniffi.mdbx_ffi.MdbxFfiException.RevisionConflict) {
                    journal.complete(databaseId, intent.operationId); throw conflict
                }
                // Equal pre-existing rows need no receipt or new business commit.
                if (vault.getOperationReceipt(intent.operationId) == null) journal.complete(databaseId, intent.operationId)
                pending.clear()
                pendingBytes = 0L
            }
            suspend fun append(mutation: EntryMutation?) {
                if (mutation == null) return
                val bytes = mutation.payloadJson.utf8Size() + mutation.title.utf8Size()
                val largeEntry = bytes.toULong() > limits.maxPayloadBytesPerCommand
                if (pending.isNotEmpty() && (pending.size >= 64 ||
                        (pendingBytes + bytes).toULong() > payloadBudget || largeEntry)) {
                    flush()
                }
                pending += mutation
                pendingBytes += bytes
                if (largeEntry) flush()
            }
            for (batch in passwords.chunked(64)) {
                val fields = customFieldDao?.getFieldsByEntryIds(batch.map { it.id }).orEmpty().groupBy { it.entryId }
                for (entry in batch) {
                    val ordered = fields[entry.id].orEmpty().sortedWith(compareBy({ it.sortOrder }, { it.id }))
                    append(passwordMutation(entry, importVault = vault, importFields = ordered))
                }
            }
            for (item in secureItems) append(secureItemMutation(item))
            for (passkey in passkeys) append(passkeyMutation(passkey))
            flush()
        }
        sessions.flushExternalWorkingCopy(databaseId, onlyIfPending = true)
        authorize()
        }
    }

    override suspend fun deletePassword(entry: PasswordEntry) {
        MdbxUnknownEntry.requireEditable(entry)
        if (entry.mdbxDatabaseId != null) passwordActions.delete(listOf(entry))
    }

    override suspend fun deletePasswords(entries: List<PasswordEntry>) {
        entries.forEach(MdbxUnknownEntry::requireEditable)
        entries.filter { it.mdbxDatabaseId != null }.groupBy { it.mdbxDatabaseId }.values.forEach { passwordActions.delete(it) }
    }

    override suspend fun upsertSecureItem(item: SecureItem) {
        item.mdbxDatabaseId?.let { requireRoomMirrorAllowed(it) }
        secureItemMutation(item)?.let { upsertMutations(listOf(it)) }
    }

    override suspend fun upsertSecureItems(items: List<SecureItem>) {
        items.mapNotNull { it.mdbxDatabaseId }.distinct().forEach { requireRoomMirrorAllowed(it) }
        upsertMutations(items.mapNotNull { secureItemMutation(it) })
    }

    override suspend fun deleteSecureItem(item: SecureItem) {
        item.mdbxDatabaseId?.let { deleteEntries(it, listOf(secureItemObjectId(item))) }
    }

    override suspend fun deleteSecureItems(items: List<SecureItem>) {
        items.groupBy { it.mdbxDatabaseId }.forEach { (databaseId, values) ->
            if (databaseId != null) deleteEntries(databaseId, values.map(::secureItemObjectId))
        }
    }

    override suspend fun upsertPasskey(passkey: PasskeyEntry) {
        passkey.mdbxDatabaseId?.let { requireRoomMirrorAllowed(it) }
        passkeyMutation(passkey)?.let { upsertMutations(listOf(it)) }
    }

    override suspend fun upsertPasskeys(passkeys: List<PasskeyEntry>) {
        passkeys.mapNotNull { it.mdbxDatabaseId }.distinct().forEach { requireRoomMirrorAllowed(it) }
        upsertMutations(passkeys.mapNotNull { passkeyMutation(it) })
    }

    override suspend fun deletePasskey(passkey: PasskeyEntry) {
        passkey.mdbxDatabaseId?.let { deleteEntries(it, listOf(passkeyObjectId(passkey))) }
    }

    override suspend fun deletePasskeys(passkeys: List<PasskeyEntry>) {
        passkeys.groupBy { it.mdbxDatabaseId }.forEach { (databaseId, values) ->
            if (databaseId != null) deleteEntries(databaseId, values.map(::passkeyObjectId))
        }
    }

    override suspend fun listSteamMaFileEntries(databaseId: Long): List<MdbxStoredVaultEntry> =
        readStoredEntries(databaseId).filter { entry ->
            !entry.deleted && entry.entryType.equals(STEAM_MAFILE_ENTRY_TYPE, ignoreCase = true)
        }

    override suspend fun upsertSteamMaFileEntry(
        databaseId: Long, entryId: String?, title: String, maFileJson: String
    ): String {
        val resolvedId = entryId?.takeIf { it.isNotBlank() } ?: steamMaFileObjectId(maFileJson)
        val existing = listSteamMaFileEntries(databaseId).firstOrNull { it.entryId == resolvedId }
        val folderId = existing?.collectionId
        return upsertSteamMaFileEntryInFolder(databaseId, resolvedId, title, maFileJson, folderId)
    }

    override suspend fun upsertSteamMaFileEntryInFolder(
        databaseId: Long, entryId: String?, title: String, maFileJson: String, folderId: String?
    ): String {
        val resolvedEntryId = entryId?.takeIf { it.isNotBlank() }
            ?: steamMaFileObjectId(maFileJson)
        val payload = JSONObject()
            .put("kind", "steam_mafile")
            .put("mdbx_folder_id", folderId)
            .put("monica_entry_id", resolvedEntryId)
            .put("steamid", steamField(maFileJson, "steamid", "SteamID").orEmpty())
            .put("account_name", steamField(maFileJson, "account_name", "accountName", "AccountName").orEmpty())
            .put("mafile_json", maFileJson)
        upsertMutations(
            listOf(
                EntryMutation(
                    databaseId = databaseId,
                    folderId = folderId,
                    entryId = resolvedEntryId,
                    entryType = STEAM_MAFILE_ENTRY_TYPE,
                    title = title,
                    payloadJson = payload.toString(),
                    deleted = false
                )
            )
        )
        return resolvedEntryId
    }

    override suspend fun saveSteamMaFileEntry(databaseId: Long, entryId: String, original: MdbxStoredVaultEntry?,
        title: String, payloadJson: String, folderId: String?): String {
        requireRoomMirrorAllowed(databaseId)
        return MdbxNativeSteamEditor(appContext, sessions, securityManager)
            .save(databaseId, entryId, original, title, payloadJson, folderId)
    }

    override suspend fun deleteSteamMaFileRecord(databaseId: Long, original: MdbxStoredVaultEntry) {
        requireRoomMirrorAllowed(databaseId)
        val ref = requireNotNull(MdbxNativeReference.decode(original.nativeRef))
        val hash = MdbxOperationJournal.digest("delete-steam:${ref.objectId}:${ref.revision}")
        journaledMdbxWrite(appContext, securityManager, sessions, databaseId, "steam", ref.objectId, hash) { vault, revision ->
            val current = requireNotNull(vault.getObjectSummary(ref.objectId))
            ref.requireCurrent(databaseId, revision.vaultId, current)
            check(!current.deleted && current.objectTypeId == STEAM_MAFILE_ENTRY_TYPE)
            MdbxNativeMutationPlan(listOf(MdbxWriteCommand.DeleteEntry(ref.objectId, current.collectionId)))
        }
    }

    override suspend fun deleteSteamMaFileEntry(databaseId: Long, entryId: String) {
        if (entryId.isNotBlank()) deleteEntries(databaseId, listOf(entryId))
    }

    override suspend fun getVaultDiagnostics(databaseId: Long): MdbxVaultDiagnostics {
        val syncState = syncStateStore.read(databaseId)
        return sessions.withNativeReadVault(databaseId) { database, vault ->
            val file = File(database.resolvedActiveFilePath())
            val native = vault.diagnosticsSummary()
            val health = vault.healthCheck()
            val status = runCatching { MdbxSyncStatus.valueOf(database.lastSyncStatus) }.getOrNull()
            val rootProjectId = Mdbx2VaultSessionExecutor.rootProjectId(vault.info().vaultId)
            val rootProjectCount = if (vault.getCollectionSummary(rootProjectId)?.deleted == false) 1 else 0
            val healthIssues = health.issues.map(::toRepositoryDiagnostic)
            val issueSummary = healthIssues
                .take(MAX_DIAGNOSTIC_ISSUE_PREVIEW)
                .joinToString(separator = "; ") { issue ->
                    "${issue.category}: ${issue.description}"
                }
                .ifBlank { "Rust health check passed" }
            MdbxVaultDiagnostics(
                databaseId = databaseId,
                filePath = file.absolutePath,
                fileExists = file.isFile,
                fileSizeBytes = file.takeIf(File::isFile)?.length() ?: 0L,
                isReadable = true,
                currentDeviceId = vault.info().deviceId,
                formatVersion = sessions.inspectVaultFormat(file),
                releaseLabel = uniffi.mdbx_ffi.mdbxRuntimeManifest().runtimeName,
                capabilityFlags = database.engineTypeEnum.capabilities.filter(database::supports).toSet()
                    .joinToString(separator = ",") { capability ->
                        capability.name.lowercase().replace('_', '-')
                    },
                defaultTigaMode = database.tigaMode,
                integrityOk = health.healthy,
                integrityMessage = issueSummary,
                healthIssues = healthIssues,
                unresolvedConflictCount = native.unresolvedConflictCount.toDiagnosticInt(),
                pendingSyncCount = pendingSyncCount(database, status, vault, syncState),
                commitCount = native.commitCount.toDiagnosticInt(),
                tombstoneCount = native.tombstoneCount.toDiagnosticInt(),
                branchCount = native.branchCount.toDiagnosticInt(),
                deviceCount = native.deviceCount.toDiagnosticInt(),
                snapshotCount = native.snapshotCount.toDiagnosticInt(),
                folderCount = (native.projectCount.toDiagnosticInt() - rootProjectCount).coerceAtLeast(0),
                indexedObjectCount = (native.entryCount + native.deletedEntryCount).toDiagnosticInt(),
                entryCount = native.entryCount.toDiagnosticInt(),
                deletedEntryCount = native.deletedEntryCount.toDiagnosticInt(),
                attachmentCount = native.attachmentCount.toDiagnosticInt(),
                externalAttachmentCount = native.externalAttachmentCount.toDiagnosticInt(),
                originalAttachmentBytes = native.originalAttachmentBytes.toDiagnosticLong(),
                storedAttachmentBytes = native.storedAttachmentBytes.toDiagnosticLong(),
                danglingParentCount = healthIssues.count {
                    it.category == "commit-chain" && it.description.contains("parent", ignoreCase = true)
                },
                danglingBranchHeadCount = healthIssues.count {
                    it.category == "commit-chain" && it.description.contains("branch", ignoreCase = true)
                },
                danglingDeviceHeadCount = healthIssues.count {
                    it.category == "stale-heads" && it.severity.requiresAction
                },
                attachmentChunkMismatchCount = healthIssues.count {
                    it.category == "attachment-chunks"
                },
                lastSyncStatus = database.lastSyncStatus,
                lastSyncError = database.lastSyncError
            )
        }
    }

    override suspend fun planHealthRepair(databaseId: Long): MdbxHealthRepairPlan =
        sessions.withVault(databaseId) { _, vault ->
            toRepositoryPlan(vault.planHealthRepair())
        }

    override suspend fun applyHealthRepair(
        databaseId: Long,
        planToken: String,
        operationId: String,
        decisions: List<MdbxHealthRepairDecision>
    ): MdbxHealthRepairApplyResult {
        val nativeDecisions = decisions.map { decision ->
            NativeMdbxHealthRepairDecision(
                repairId = decision.repairId,
                choice = toNativeChoice(decision.choice)
            )
        }
        val nativeResult = if (decisions.any { it.choice == MdbxHealthRepairChoice.CANCEL }) {
            sessions.withVault(databaseId) { _, vault ->
                MdbxSourceLease.active()!!.beforeWrite()
                vault.applyHealthRepair(planToken, operationId, nativeDecisions)
            }
        } else {
            sessions.withUserMutatingVault(databaseId) { _, vault ->
                MdbxSourceLease.active()!!.beforeWrite()
                vault.applyHealthRepair(planToken, operationId, nativeDecisions)
            }
        }
        return toRepositoryResult(nativeResult)
    }

    override suspend fun getPendingSyncCount(databaseId: Long): Int {
        val database = databaseDao.getDatabaseById(databaseId) ?: return 0
        val status = runCatching { MdbxSyncStatus.valueOf(database.lastSyncStatus) }.getOrNull()
        if (status == MdbxSyncStatus.LOCAL_ONLY || status == MdbxSyncStatus.IN_SYNC) {
            return 0
        }

        val syncState = syncStateStore.read(databaseId)
        return sessions.withNativeReadVault(databaseId) { current, vault ->
            val currentStatus = runCatching { MdbxSyncStatus.valueOf(current.lastSyncStatus) }.getOrNull()
            pendingSyncCount(current, currentStatus, vault, syncState)
        }
    }

    override suspend fun setProjectTags(databaseId: Long, projectId: String, tags: List<String>) {
        val desired = normalizeProjectTags(tags)
        sessions.withUserMutatingVault(databaseId) { _, vault ->
            val existing = projectTagRecords(vault, projectId)
            val existingByKey = existing.associateBy { it.name.normalizedProjectTagKey() }
            val desiredKeys = desired.map { it.normalizedProjectTagKey() }.toSet()
            val commands = buildList {
                existing
                    .filter { it.name.normalizedProjectTagKey() !in desiredKeys }
                    .forEach { add(MdbxWriteCommand.DeleteObjectLabel(it.labelId)) }

                desired.forEach { tag ->
                    val existingLabel = existingByKey[tag.normalizedProjectTagKey()]
                    if (existingLabel == null) {
                        add(
                            MdbxWriteCommand.CreateObjectLabel(
                                labelId = UUID.randomUUID().toString(),
                                collectionId = projectId,
                                name = tag,
                                payloadJson = projectTagPayload(tag),
                                payloadSchemaVersion = PROJECT_TAG_PAYLOAD_SCHEMA_VERSION
                            )
                        )
                    } else if (existingLabel.name != tag ||
                        !isProjectTagPayload(existingLabel.payloadJson)
                    ) {
                        add(
                            MdbxWriteCommand.UpdateObjectLabel(
                                labelId = existingLabel.labelId,
                                name = tag,
                                payloadJson = projectTagPayload(tag),
                                payloadSchemaVersion = PROJECT_TAG_PAYLOAD_SCHEMA_VERSION
                            )
                        )
                    }
                }
            }
            if (commands.isNotEmpty()) {
                MdbxSourceLease.active()!!.beforeWrite()
                vault.executeWriteOperation(
                    operationId = UUID.randomUUID().toString(),
                    operationKind = "monica-project-tags",
                    commands = commands
                )
                markPendingUpload(databaseId)
            }
        }
    }

    override suspend fun listProjectTags(databaseId: Long, projectId: String): List<String> =
        sessions.withNativeReadVault(databaseId,
            uniffi.mdbx_ffi.MdbxTigaScope(uniffi.mdbx_ffi.MdbxTigaScopeType.PROJECT, projectId)) { _, vault ->
            projectTagRecords(vault, projectId)
                .map { it.name }
                .sortedWith(String.CASE_INSENSITIVE_ORDER)
        }

    override suspend fun listAllProjectTags(databaseId: Long): List<MdbxProjectTagSummary> =
        sessions.withNativeReadVault(databaseId) { _, vault ->
            val counts = linkedMapOf<String, Pair<String, Int>>()
            vault.listAllProjects()
                .filterNot { it.title == Mdbx2VaultSessionExecutor.ROOT_PROJECT_TITLE }
                .forEach { project ->
                    projectTagRecords(vault, project.collectionId).forEach { label ->
                        val tag = label.name.trim()
                        if (tag.isBlank()) return@forEach
                        val key = tag.normalizedProjectTagKey()
                        val current = counts[key]
                        counts[key] = (current?.first ?: tag) to ((current?.second ?: 0) + 1)
                    }
                }
            counts.values
                .map { (tag, count) -> MdbxProjectTagSummary(tag, count) }
                .sortedWith(
                    compareByDescending<MdbxProjectTagSummary> { it.projectCount }
                        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.tag }
                )
        }

    override suspend fun searchProjects(
        databaseId: Long,
        query: String,
        requiredTags: List<String>
    ): List<MdbxProjectSearchResult> = sessions.withNativeReadVault(databaseId) { _, vault ->
        val normalized = query.trim()
        val normalizedRequiredTags = normalizeProjectTags(requiredTags)
            .map { it.normalizedProjectTagKey() }
        vault.listAllProjects()
            .asSequence()
            .filterNot { it.title == Mdbx2VaultSessionExecutor.ROOT_PROJECT_TITLE }
            .filter { normalized.isEmpty() || it.title.contains(normalized, ignoreCase = true) }
            .map { project ->
                val tags = projectTagRecords(vault, project.collectionId).map { it.name }
                project to tags
            }
            .filter { (_, tags) ->
                normalizedRequiredTags.isEmpty() ||
                    tags.map { it.normalizedProjectTagKey() }.containsAll(normalizedRequiredTags)
            }
            .map { project ->
                val (summary, tags) = project
                MdbxProjectSearchResult(
                    projectId = summary.collectionId,
                    title = summary.title,
                    parentFolderId = summary.groupId,
                    entryTypes = vault.projectEntryTypes(summary.collectionId),
                    tags = tags.sortedWith(String.CASE_INSENSITIVE_ORDER),
                    updatedAt = summary.updatedAt
                )
            }.toList()
    }

    private fun MdbxVault.projectEntryTypes(collectionId: String): List<String> {
        val types = linkedSetOf<String>()
        var cursor: String? = null
        do {
            val page = listObjectSummaries(collectionId, null, 100u, cursor)
            for (item in page.items) if (!item.deleted) types += item.objectTypeId
            cursor = page.nextCursor
        } while (cursor != null)
        return types.toList()
    }

    override suspend fun getCurrentHeadCommitId(databaseId: Long): String? =
        sessions.withNativeReadVault(databaseId) { _, vault ->
            val branches = vault.listBranches()
            branches.firstOrNull { branch ->
                branch.branchName.equals("main", ignoreCase = true)
            }?.headCommitId ?: branches.maxByOrNull { it.updatedAt }?.headCommitId
        }

    override suspend fun listDeltaHistory(databaseId: Long): List<MdbxDeltaSummary> =
        sessions.withNativeReadVault(databaseId) { _, vault ->
            buildList {
                var cursor: String? = null
                while (size < MAX_HISTORY_ITEMS) {
                    val pageSize = minOf(HISTORY_PAGE_SIZE, MAX_HISTORY_ITEMS - size).toUInt()
                    val page = vault.listCommitHistory(pageSize, cursor)
                    page.items.forEach { item ->
                        val changes = item.changes.map { change ->
                            MdbxCommitChangeSummary(
                                objectType = change.objectType,
                                objectId = change.objectId,
                                action = change.action,
                                fields = change.fields
                            )
                        }
                        val objectIds = item.changes.map { it.objectId }.distinct()
                        val objectPreview = summarizeHistoryObjects(changes)
                        val fieldSummary = item.changes
                            .flatMap { change ->
                                change.fields.ifEmpty { listOf(change.action) }
                            }
                            .filter { it.isNotBlank() }
                            .distinct()
                            .joinToString(separator = ", ")
                            .ifBlank { "metadata" }
                        add(
                            MdbxDeltaSummary(
                                commitId = item.commitId,
                                deviceId = item.deviceId,
                                localSeq = item.localSeq.toLong(),
                                commitKind = item.commitKind,
                                changeScope = item.changeScope,
                                changedObjectIds = JSONArray(objectIds).toString(),
                                changedObjectPreview = objectPreview,
                                changedFieldSummary = fieldSummary,
                                parentCount = item.parentIds.size,
                                createdAt = item.createdAt,
                                operationId = item.operationId,
                                operationKind = item.operationKind,
                                branchName = item.branchName,
                                message = item.message,
                                changes = changes,
                                legacy = item.legacy
                            )
                        )
                    }
                    cursor = page.nextCursor
                    if (cursor == null || page.items.isEmpty()) break
                }
            }
        }

    override suspend fun listCommitDiff(databaseId: Long, commitId: String): List<MdbxCommitDiff> =
        sessions.withVault(databaseId) { _, vault ->
            val rootProjectId = Mdbx2VaultSessionExecutor.rootProjectId(vault.info().vaultId)
            val collectionPaths = collectionDisplayPaths(vault, rootProjectId)
            vault.listCommitDiff(commitId).map { diff ->
                val objectSummary = runCatching { vault.getObjectSummary(diff.objectId) }.getOrNull()
                MdbxCommitDiff(
                    commitId = diff.commitId,
                    objectType = diff.objectType,
                    objectId = diff.objectId,
                    displayTitle = diff.currentTitle ?: diff.previousTitle,
                    storagePath = diff.collectionId?.let(collectionPaths::get),
                    previousTitle = diff.previousTitle,
                    currentTitle = diff.currentTitle,
                    previousPayloadPreview = diff.previousPayloadPreview,
                    currentPayloadPreview = diff.currentPayloadPreview,
                    previousDeleted = diff.previousDeleted,
                    currentDeleted = diff.currentDeleted,
                    changedFields = diff.changedFields,
                    createdAt = diff.createdAt,
                    contentType = objectSummary?.objectTypeId
                )
            }
        }

    override suspend fun revertCommit(databaseId: Long, commitId: String): Int =
        sessions.withUserMutatingVault(databaseId) { _, vault ->
            MdbxSourceLease.active()!!.beforeWrite()
            vault.revertCommit(
                commitId = commitId,
                operationId = UUID.randomUUID().toString(),
                device = snapshotDeviceContext()
            ).revertedObjectCount.toInt()
        }

    override suspend fun listSnapshots(databaseId: Long): List<MdbxSnapshotSummary> =
        sessions.withNativeReadVault(databaseId) { _, vault ->
            buildList {
                var cursor: String? = null
                while (size < MAX_SNAPSHOT_ITEMS) {
                    val pageSize = minOf(SNAPSHOT_PAGE_SIZE, MAX_SNAPSHOT_ITEMS - size).toUInt()
                    val page = vault.listManagedSnapshots(pageSize, cursor)
                    page.items.forEach { snapshot -> add(snapshot.toRepositorySummary()) }
                    cursor = page.nextCursor
                    if (cursor == null || page.items.isEmpty()) break
                }
            }
        }

    override suspend fun createSnapshot(
        databaseId: Long,
        name: String,
        fullSnapshot: Boolean,
        autoPrune: Boolean
    ): MdbxSnapshotSummary {
        check(!autoPrune) { "Automatic MDBX2 snapshot creation is managed by retention policy" }
        return sessions.withUserMutatingVault(databaseId) { _, vault ->
            // MDBX2 snapshots always capture the complete authenticated vault state.
            MdbxSourceLease.active()!!.beforeWrite()
            vault.createManualSnapshot(name, snapshotDeviceContext()).toRepositorySummary()
        }
    }

    override suspend fun deleteSnapshot(databaseId: Long, snapshotId: String) {
        sessions.withUserMutatingVault(databaseId) { _, vault ->
            MdbxSourceLease.active()!!.beforeWrite()
            vault.deleteSnapshot(snapshotId, snapshotDeviceContext())
        }
    }

    override suspend fun revertToSnapshot(databaseId: Long, snapshotId: String): Int =
        sessions.withUserMutatingVault(databaseId) { _, vault ->
            MdbxSourceLease.active()!!.beforeWrite()
            vault.restoreSnapshot(snapshotId, snapshotDeviceContext()).affectedObjectCount.toInt()
        }

    override suspend fun pruneAutomaticSnapshots(
        databaseId: Long,
        keepCount: Int?,
        maxBytes: Long?
    ): Int = sessions.withUserMutatingVault(databaseId) { _, vault ->
        val keepLatest = (keepCount ?: 0).coerceAtLeast(0).toUInt()
        val plan = vault.planAutomaticSnapshotPrune(keepLatest)
        if (plan.candidates.isEmpty()) {
            0
        } else {
            MdbxSourceLease.active()!!.beforeWrite()
            vault.pruneAutomaticSnapshots(
                planToken = plan.planToken,
                keepLatest = keepLatest,
                device = snapshotDeviceContext()
            ).deletedSnapshotIds.size
        }
    }

    override suspend fun getSnapshotStructurePreview(
        databaseId: Long,
        snapshotId: String
    ): MdbxStructurePreview = sessions.withVault(databaseId) { _, vault ->
        val preview = vault.getSnapshotStructurePreview(snapshotId)
        val snapshots = vault.listManagedSnapshots(MAX_SNAPSHOT_ITEMS.toUInt(), null).items
        val snapshotName = snapshots.firstOrNull { it.snapshotId == snapshotId }?.name
            ?: snapshotId.take(SHORT_ID_LENGTH)
        val rootIds = (preview.currentNodes + preview.snapshotNodes)
            .filter { node ->
                node.nodeType.equals("folder", ignoreCase = true) &&
                    node.name == Mdbx2VaultSessionExecutor.ROOT_PROJECT_TITLE
            }
            .mapTo(mutableSetOf()) { it.id }
        MdbxStructurePreview(
            snapshotId = preview.snapshotId,
            snapshotName = snapshotName,
            currentNodes = preview.currentNodes.mapNotNull { it.toRepositoryNode(rootIds) },
            snapshotNodes = preview.snapshotNodes.mapNotNull { it.toRepositoryNode(rootIds) },
            currentItemCount = preview.currentItemCount.toInt(),
            snapshotItemCount = preview.snapshotItemCount.toInt()
        )
    }

    internal suspend fun prepareLanSyncArtifacts(databaseId: Long, directory: File, includeBootstrap: Boolean): String =
        withReadVaultForSync(databaseId) { database, vault ->
            requireMdbxRemoteVaultAllowed(vault)
            requireLanAttachmentsPortable(vault)
            check(directory.mkdirs() || directory.isDirectory)
            val bundle = vault.exportManualSyncBundle(File(directory, "changes.mdbxsync").absolutePath)
            if (includeBootstrap) {
                val backup = uniffi.mdbx_ffi.createPortableBackup(database.resolvedActiveFilePath(), File(directory, "vault.mdbx").absolutePath)
                check(backup.vaultId == bundle.vaultId) { "Vault identity changed" }
            }
            bundle.vaultId
        }

    internal suspend fun applyLanSyncFile(databaseId: Long, file: File): Int =
        sessions.withUserMutatingVault(databaseId) { _, vault ->
            requireMdbxRemoteVaultAllowed(vault)
            requireLanAttachmentsPortable(vault)
            val result = vault.applyManualSyncBundle(file.absolutePath)
            check(result.missingParentCount == 0u) { "The sync bundle has missing dependencies" }
            if (result.appliedCommits > 0u || result.conflictCount > 0u) markPendingUpload(databaseId)
            result.conflictCount.toInt()
        }

    private fun requireLanAttachmentsPortable(vault: uniffi.mdbx_ffi.MdbxVault) {
        val references = vault.listExternalBlobReferences(null, 1u)
        if (references.rawReferenceCount > 0u || references.uniqueReferenceCount > 0u ||
            references.items.isNotEmpty() || vault.diagnosticsSummary().externalAttachmentCount > 0u) {
            throw takagi.ru.monica.lansync.LanSyncException("external_blobs")
        }
    }

    override suspend fun exportSyncBundle(databaseId: Long, baseCommitId: String?): MdbxSyncBundle {
        require(baseCommitId.isNullOrBlank()) {
            "MDBX2 manual sync exports a complete authenticated bundle; incremental base commits are not accepted"
        }
        return sessions.withVault(databaseId) { _, vault ->
            val temporary = newManualSyncBundleFile()
            try {
                val info = vault.exportManualSyncBundle(temporary.absolutePath)
                require(info.fileSizeBytes <= MAX_MANUAL_SYNC_BUNDLE_BYTES.toULong()) {
                    "MDBX2 manual sync bundle exceeds the Android text-transfer limit"
                }
                val payload = temporary.inputStream().buffered().use { input ->
                    input.readBytesBounded(MAX_MANUAL_SYNC_BUNDLE_BYTES)
                }
                try {
                    val payloadHash = sha256Hex(payload)
                    check(payloadHash.equals(info.payloadSha256.toHex(), ignoreCase = true)) {
                        "MDBX2 manual sync bundle digest changed after export"
                    }
                    MdbxSyncBundle(
                        bundleId = payloadHash,
                        baseCommitId = null,
                        headCommitId = info.headCommitId,
                        commitCount = info.commitCount.toInt(),
                        payloadJson = JSONObject()
                            .put("format", MDBX2_MANUAL_SYNC_PAYLOAD_FORMAT)
                            .put("vault_id", info.vaultId)
                            .put("source_device_id", info.sourceDeviceId)
                            .put("encoding", "base64")
                            .put("data", Base64.encodeToString(payload, Base64.NO_WRAP))
                            .toString(),
                        payloadHash = payloadHash,
                        createdAt = info.exportedAt
                    )
                } finally {
                    payload.fill(0)
                }
            } finally {
                temporary.delete()
            }
        }
    }

    override suspend fun importSyncBundle(
        databaseId: Long,
        bundle: MdbxSyncBundle
    ): MdbxApplyResult {
        val envelope = JSONObject(bundle.payloadJson)
        require(envelope.optString("format") == MDBX2_MANUAL_SYNC_PAYLOAD_FORMAT) {
            "Unsupported MDBX2 manual sync payload"
        }
        require(envelope.optString("encoding") == "base64") {
            "Unsupported MDBX2 manual sync encoding"
        }
        val encoded = envelope.getString("data")
        require(encoded.length <= MAX_MANUAL_SYNC_BASE64_CHARACTERS) {
            "MDBX2 manual sync payload exceeds the Android text-transfer limit"
        }
        val payload = Base64.decode(encoded, Base64.NO_WRAP)
        try {
            require(payload.size.toLong() <= MAX_MANUAL_SYNC_BUNDLE_BYTES) {
                "MDBX2 manual sync payload exceeds the Android text-transfer limit"
            }
            val payloadHash = sha256Hex(payload)
            require(payloadHash.equals(bundle.payloadHash, ignoreCase = true)) {
                "MDBX2 manual sync payload hash mismatch"
            }
            return sessions.withMutatingVault(databaseId) { _, vault ->
                val temporary = newManualSyncBundleFile()
                try {
                    temporary.outputStream().buffered().use { output -> output.write(payload) }
                    val result = vault.applyManualSyncBundle(temporary.absolutePath)
                    check(result.bundle.payloadSha256.toHex().equals(payloadHash, ignoreCase = true)) {
                        "MDBX2 authenticated bundle digest does not match its transfer envelope"
                    }
                    if (result.appliedCommits > 0u || result.conflictCount > 0u) {
                        markPendingUpload(databaseId)
                    }
                    MdbxApplyResult(
                        appliedObjectCount = result.appliedCommits.toInt(),
                        keptLocalObjectCount = result.skippedCommits.toInt(),
                        conflictCount = result.conflictCount.toInt(),
                        tombstoneCount = 0
                    )
                } finally {
                    temporary.delete()
                }
            }
        } finally {
            payload.fill(0)
        }
    }

    internal suspend fun runBenchmark(
        databaseId: Long,
        operationCount: Int
    ): MdbxBenchmarkResult = sessions.withUserMutatingVault(databaseId) { database, vault ->
        val count = operationCount.coerceIn(1, MAX_METADATA_BENCHMARK_OPERATIONS)
        val activeFile = File(database.resolvedActiveFilePath())
        val beforeBytes = vaultArtifactBytes(activeFile)
        val nativeResult = vault.runMetadataBenchmark(count.toUInt())
        markPendingUpload(databaseId)
        val afterBytes = vaultArtifactBytes(activeFile)
        MdbxBenchmarkResult(
            runId = UUID.randomUUID().toString(),
            scenario = "rust-metadata-commit",
            operationCount = nativeResult.operationCount.toInt(),
            elapsedMs = nativeResult.elapsedMs.toLong(),
            fileDeltaBytes = afterBytes - beforeBytes,
            createdAt = Instant.now().toString()
        )
    }

    override suspend fun flushPendingWorkingCopy(databaseId: Long) {
        sessions.flushExternalWorkingCopy(databaseId, onlyIfPending = true)
    }

    override suspend fun flushWorkingCopy(databaseId: Long) {
        sessions.flushExternalWorkingCopy(databaseId, onlyIfPending = false)
    }
    override suspend fun listConflicts(databaseId: Long): List<MdbxConflictSummary> =
        sessions.withVault(databaseId) { _, vault ->
            buildList {
                var cursor: String? = null
                while (size < MAX_CONFLICT_ITEMS) {
                    val pageSize = minOf(MAX_CONFLICT_PAGE_SIZE, MAX_CONFLICT_ITEMS - size).toUInt()
                    val page = vault.listUnresolvedConflictSummaries(
                        objectType = null,
                        pageSize = pageSize,
                        cursor = cursor
                    )
                    page.items.forEach { conflict ->
                        add(
                            MdbxConflictSummary(
                                conflictId = conflict.conflictId,
                                objectType = conflict.objectType,
                                objectId = conflict.objectId,
                                baseCommitId = conflict.baseCommitId,
                                localCommitId = conflict.localCommitId,
                                incomingCommitId = conflict.incomingCommitId,
                                conflictingFields = JSONArray(conflict.conflictingFields).toString(),
                                createdAt = conflict.createdAt
                            )
                        )
                    }
                    cursor = page.nextCursor
                    if (cursor == null || page.items.isEmpty()) break
                }
            }
        }

    override suspend fun resolveConflict(
        databaseId: Long,
        conflictId: String,
        resolution: MdbxConflictResolution
    ) {
        val choice = when (resolution) {
            MdbxConflictResolution.LOCAL_WINS,
            MdbxConflictResolution.MARK_RESOLVED -> MdbxConflictChoice.LOCAL_WINS
            MdbxConflictResolution.INCOMING_WINS -> MdbxConflictChoice.INCOMING_WINS
            MdbxConflictResolution.CUSTOM_MERGE -> {
                error("Custom MDBX2 conflict merge requires an explicit merged payload")
            }
        }
        sessions.withUserMutatingVault(databaseId) { _, vault ->
            MdbxSourceLease.active()!!.beforeWrite()
            vault.resolveConflict(conflictId, choice)
        }
    }

    override suspend fun upsertAttachment(
        databaseId: Long,
        parentEntryId: String,
        attachment: Attachment
    ): Unit = withContext(Dispatchers.IO) {
        require(attachment.sizeBytes in 0..MAX_ATTACHMENT_BYTES) {
            "MDBX2 attachment exceeds ${MAX_ATTACHMENT_BYTES / (1024 * 1024)} MiB"
        }
        val localPath = attachment.localPath?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("Attachment has no local content")
        val wrappedCek = attachment.wrappedCek?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("Attachment has no local content key")
        val authorized = mdbxAttachmentAuthorization()
        val request = kotlinx.coroutines.currentCoroutineContext()
        val cek = attachmentKeyVault.unwrap(wrappedCek)
        val plaintext = try {
            attachmentStorage.openDecryptedStream(localPath, cek).use { stream ->
                stream.readMdbxAttachment(attachment.sizeBytes, MAX_ATTACHMENT_BYTES, attachment.sha256Hex) {
                    request.ensureActive(); authorized()
                }
            }
        } finally {
            cek.fill(0)
        }
        try {
            nativeAttachments.mutate(databaseId, parentEntryId, attachment, { vaultId ->
                attachment.mdbxAttachmentId ?: mdbx2PhysicalAttachmentId(vaultId, attachmentObjectId(parentEntryId, attachment))
            }, plaintext)
        } finally { plaintext.fill(0) }
        Unit
    }

    override suspend fun upsertExternalAttachmentRef(
        databaseId: Long,
        parentEntryId: String,
        attachment: Attachment,
        externalUri: String
    ) {
        upsertAttachment(databaseId, parentEntryId, attachment)
    }

    override suspend fun deleteAttachment(
        databaseId: Long,
        parentEntryId: String,
        attachment: Attachment
    ) {
        nativeAttachments.mutate(databaseId, parentEntryId, attachment, { vaultId ->
            attachment.mdbxAttachmentId ?: mdbx2PhysicalAttachmentId(vaultId, attachmentObjectId(parentEntryId, attachment))
        }, null)
    }

    private val nativeAttachments by lazy { MdbxNativeAttachmentEditor(appContext, databaseDao, securityManager) }

    override suspend fun refreshAttachmentProjection(databaseId: Long, parentEntryId: String, attachment: Attachment): Attachment? {
        val active = mdbxAttachmentAuthorization()
        return sessions.withAutofillReadVault(databaseId, active) { source, vault, _, check ->
            requireMdbxAppReplicaAllowed(source)
            val revision = vault.getVaultRevision()
            val id = attachment.mdbxAttachmentId ?: mdbx2PhysicalAttachmentId(revision.vaultId, attachmentObjectId(parentEntryId, attachment))
            val record = vault.getAttachment(id)?.takeUnless { it.deleted } ?: return@withAutofillReadVault null
            check(record.entryId == mdbx2PhysicalEntryId(revision.vaultId, parentEntryId))
            val bytes = vault.readAttachmentContent(id, MAX_ATTACHMENT_BYTES.toULong())
            try {
                val blob = attachmentStorage.writeEncrypted(bytes.inputStream())
                try {
                    check(vault.getVaultRevision() == revision); check()
                    attachment.copy(mdbxAttachmentId = id, mdbxOperationId = null, mdbxPendingAction = null,
                        fileName = record.fileName, mimeType = record.mediaType ?: DEFAULT_MIME_TYPE,
                        sizeBytes = record.originalSize.toLong(), sha256Hex = record.contentHash,
                        localPath = blob.relativePath, wrappedCek = attachmentKeyVault.wrap(blob.cek),
                        downloadState = takagi.ru.monica.attachments.model.AttachmentDownloadState.DOWNLOADED.name)
                } catch (error: Throwable) {
                    attachmentStorage.delete(blob.relativePath)
                    throw error
                } finally { blob.cek.fill(0) }
            } finally { bytes.fill(0) }
        }
    }

    private suspend fun upsertMutations(mutations: List<EntryMutation>, onCommitted: ((Set<String>) -> Unit)? = null) {
        mutations.groupBy { it.databaseId }.forEach { (databaseId, grouped) ->
            sessions.withMutatingVault(databaseId) { _, vault ->
                upsertMutationsInVault(databaseId, vault, grouped, onCommitted)
            }
        }
    }

    private suspend fun upsertMutationsInVault(
        databaseId: Long,
        vault: MdbxVault,
        grouped: List<EntryMutation>,
        onCommitted: ((Set<String>) -> Unit)? = null,
        useDefaultBatchLimits: Boolean = false,
        operationId: String? = null,
    ) {
        val revision = vault.getVaultRevision()
        val vaultId = revision.vaultId
        val rootProjectId = Mdbx2VaultSessionExecutor.rootProjectId(vaultId)
        val mutationsWithPhysicalIds = grouped.map { mutation ->
            mutation to mdbx2PhysicalEntryId(vaultId, mutation.entryId)
        }
        val snapshot = vault.loadMdbx2EntryMutationSnapshot(
            requestedObjectIds = mutationsWithPhysicalIds.mapTo(linkedSetOf()) { it.second },
            preferredCollectionIds = grouped.mapNotNullTo(linkedSetOf()) { mutation ->
                mutation.folderId?.takeIf(String::isNotBlank)
            },
            rootCollectionId = rootProjectId
        )
        val needsAndroidRoot = vault.getCollectionSummary(rootProjectId) == null
        val unchanged = linkedSetOf<String>()
        val commandGroups = mutationsWithPhysicalIds.mapIndexed { index, (mutation, physicalEntryId) ->
            val desiredProjectId = mutation.folderId
                ?.takeIf { it.isNotBlank() && it in snapshot.activeCollectionIds }
                ?: rootProjectId
            val current = snapshot.objectsById[physicalEntryId]
            require(current == null || current.objectTypeId == mutation.entryType) {
                "Cannot replace an MDBX object with a different entry type"
            }
            require(current == null || current.payloadSchemaVersion == 1u) { "This MDBX schema is read-only" }
            if (current != null) {
                require(!current.deleted) { "Restore the native tombstone explicitly" }
                val original = requireNotNull(vault.revealObjectWithLimits(physicalEntryId,
                    uniffi.mdbx_ffi.MdbxObjectDisclosureLimits(4uL * 1024uL * 1024uL)).`object`)
                val same = current.title == mutation.title && current.collectionId == desiredProjectId &&
                    Json.parseToJsonElement(original.payloadJson) == Json.parseToJsonElement(mutation.payloadJson) && !mutation.deleted
                require(same) { "Reload the MDBX object in its native editor before replacing it" }
                unchanged += mutation.entryId
                return@mapIndexed emptyList<MdbxWriteCommand>()
            }
            buildList {
                // CLI vaults need not contain Android's default collection. Create
                // it atomically with the first write, retaining the vault identity
                // and every existing collection. A failed write rolls this back too.
                if (index == 0 && needsAndroidRoot) {
                    add(MdbxWriteCommand.CreateProject(rootProjectId, Mdbx2VaultSessionExecutor.ROOT_PROJECT_TITLE))
                }
                if (current == null) {
                    add(
                        MdbxWriteCommand.CreateEntry(
                            entryId = physicalEntryId,
                            projectId = desiredProjectId,
                            entryType = mutation.entryType,
                            title = mutation.title,
                            payloadJson = mutation.payloadJson
                        )
                    )
                } else {
                    if (current.deleted) {
                        add(MdbxWriteCommand.RestoreEntry(physicalEntryId, current.collectionId))
                    }
                    if (current.collectionId != desiredProjectId) {
                        add(
                            MdbxWriteCommand.MoveEntry(
                                entryId = physicalEntryId,
                                projectId = current.collectionId,
                                targetProjectId = desiredProjectId
                            )
                        )
                    }
                    add(
                        MdbxWriteCommand.UpdateEntry(
                            entryId = physicalEntryId,
                            projectId = desiredProjectId,
                            entryType = mutation.entryType,
                            title = mutation.title,
                            payloadJson = mutation.payloadJson
                        )
                    )
                }
                if (mutation.deleted) {
                    add(MdbxWriteCommand.DeleteEntry(physicalEntryId, desiredProjectId))
                }
            }
        }
        check(vault.getVaultRevision() == revision) { "MDBX changed while checking the import" }
        if (unchanged.isNotEmpty()) onCommitted?.invoke(unchanged)
        executeEntryCommandGroups(
            databaseId = databaseId,
            vault = vault,
            operationKind = "monica-upsert-entries",
            commandGroups = commandGroups,
            expectedRevision = revision,
            useDefaultBatchLimits = useDefaultBatchLimits,
            baseOperationId = operationId ?: UUID.randomUUID().toString(),
            onCommitted = { commands ->
                if (onCommitted != null) {
                    val physicalIds = commands.mapNotNull { command ->
                        when (command) {
                            is MdbxWriteCommand.CreateEntry -> command.entryId
                            is MdbxWriteCommand.UpdateEntry -> command.entryId
                            else -> null
                        }
                    }.toSet()
                    onCommitted(mutationsWithPhysicalIds.filter { it.second in physicalIds }
                        .mapTo(linkedSetOf()) { it.first.entryId })
                }
            }
        )
    }

    private suspend fun deleteEntries(databaseId: Long, entryIds: List<String>) {
        sessions.withMutatingVault(databaseId) { _, vault ->
            val revision = vault.getVaultRevision()
            val vaultId = revision.vaultId
            val physicalEntryIds = entryIds.distinct().associateWith { entryId ->
                mdbx2PhysicalEntryId(vaultId, entryId)
            }
            val snapshot = vault.loadMdbx2EntryMutationSnapshot(
                requestedObjectIds = physicalEntryIds.values.toSet(),
                preferredCollectionIds = emptySet(),
                rootCollectionId = Mdbx2VaultSessionExecutor.rootProjectId(vaultId)
            )
            val commandGroups = physicalEntryIds.values.mapNotNull { physicalEntryId ->
                snapshot.objectsById[physicalEntryId]
                    ?.takeUnless { it.deleted }
                    ?.let { summary ->
                        listOf(MdbxWriteCommand.DeleteEntry(physicalEntryId, summary.collectionId))
                    }
            }
            executeEntryCommandGroups(
                databaseId = databaseId,
                vault = vault,
                operationKind = "monica-delete-entries",
                commandGroups = commandGroups,
                expectedRevision = revision
            )
        }
    }

    private suspend fun executeEntryCommandGroups(
        databaseId: Long,
        vault: MdbxVault,
        operationKind: String,
        commandGroups: List<List<MdbxWriteCommand>>,
        expectedRevision: uniffi.mdbx_ffi.MdbxVaultRevision,
        useDefaultBatchLimits: Boolean = false,
        baseOperationId: String = UUID.randomUUID().toString(),
        onCommitted: (List<MdbxWriteCommand>) -> Unit = {},
    ) {
        val batches = try { planMdbx2WriteBatches(
            commandGroups = commandGroups,
            baseOperationId = baseOperationId,
            defaultLimits = defaultWriteOperationLimits(),
            useDefaultBatchLimits = useDefaultBatchLimits,
        ) } catch (invalid: IllegalArgumentException) {
            // Planning has not entered a native mutation.
            throw MdbxImportRejectedException(invalid)
        }
        var revision = expectedRevision
        fun execute(batch: Mdbx2WriteBatch) {
            val receipt = try { vault.commitNativeOperation(revision, operationKind, batch.commands,
                operationId = batch.operationId,
                limits = uniffi.mdbx_ffi.defaultCompositeWriteOperationLimits().copy(writeLimits = batch.limits))
            } catch (failure: MdbxNativeWriteNotApplied) {
                if (!useDefaultBatchLimits && failure.code == uniffi.mdbx_ffi.MdbxNativeWriteFailureCode.RESOURCE_LIMIT)
                    throw MdbxImportRejectedException(failure)
                throw failure
            }
            // Advance only our own branch; an intervening independent commit must still conflict.
            revision = revision.copy(branches = revision.branches.map {
                if (it.branchName == "main") it.copy(headCommitId = receipt.operation.commitId) else it
            })
        }
        suspend fun acknowledge(commands: List<MdbxWriteCommand>) {
            try { markPendingUpload(databaseId) }
            finally { onCommitted(commands) }
        }
        batches.forEach { batch ->
            if (useDefaultBatchLimits) {
                executeMdbx2ImportBatch(batch, ::execute, ::acknowledge)
            } else {
                execute(batch)
                acknowledge(batch.commands)
            }
        }
    }

    private suspend fun markPendingUpload(databaseId: Long) {
        val database = databaseDao.getDatabaseById(databaseId) ?: return
        if (database.isRemoteSource()) {
            databaseDao.updateSyncStatus(databaseId, MdbxSyncStatus.PENDING_UPLOAD.name, null)
        }
    }

    private fun pendingSyncCount(
        database: LocalMdbxDatabase,
        status: MdbxSyncStatus?,
        vault: MdbxVault,
        syncState: MdbxSyncStateSnapshot
    ): Int {
        if (status == MdbxSyncStatus.LOCAL_ONLY || status == MdbxSyncStatus.IN_SYNC) return 0
        if (status == MdbxSyncStatus.CONFLICT) {
            return vault.diagnosticsSummary().unresolvedConflictCount
                .toDiagnosticInt()
                .coerceAtLeast(1)
        }

        // Status describes the last attempt, not the presence of local edits.
        // Compare opaque Rust inventories before estimating a count from dates:
        // clock skew, imported history and failed connections cannot invent edits.
        if (database.isRemoteSource() && syncState.vaultId == vault.info().vaultId) {
            val synced = syncState.syncedCommitInventory ?: syncState.exportCheckpoint?.commitInventory
            if (synced != null && synced == vault.incrementalSyncCheckpoint().commitInventory) return 0
        }

        val currentDeviceId = vault.info().deviceId
        val lastSyncedAt = database.lastSyncedAt
        var cursor: String? = null
        var count = 0
        var scanned = 0
        while (scanned < MAX_PENDING_SYNC_ITEMS) {
            val pageSize = minOf(
                PENDING_SYNC_PAGE_SIZE,
                MAX_PENDING_SYNC_ITEMS - scanned
            ).toUInt()
            val page = vault.listCommitHistory(pageSize, cursor)
            scanned += page.items.size
            page.items.forEach { item ->
                if (item.deviceId != currentDeviceId) return@forEach
                val createdAtMillis = runCatching {
                    Instant.parse(item.createdAt).toEpochMilli()
                }.getOrNull()
                if (lastSyncedAt == null || createdAtMillis == null || createdAtMillis > lastSyncedAt) {
                    count += 1
                }
            }
            cursor = page.nextCursor
            if (cursor == null || page.items.isEmpty()) break
        }
        return count.coerceIn(1, MAX_PENDING_SYNC_ITEMS)
    }

    private suspend fun passwordMutation(
        entry: PasswordEntry,
        importVault: MdbxVault? = null,
        importFields: List<takagi.ru.monica.data.CustomField>? = null,
    ): EntryMutation? {
        val databaseId = entry.mdbxDatabaseId ?: return null
        val normalizedImport = importVault != null
        MdbxUnknownEntry.requireEditable(entry)
        entry.replicaGroupId?.takeIf { ':' !in it && runCatching { UUID.fromString(it) }.isSuccess }?.let { nativeId ->
            // Imports already hold this vault's non-reentrant lock, including resumed UUID-based rows.
            val native = if (importVault != null) importVault.getObjectSummary(nativeId)
                else sessions.withNativeReadVault(databaseId) { _, vault -> vault.getObjectSummary(nativeId) }
            require(native == null || native.objectTypeId == "login") {
                "Cannot edit a native MDBX object through the password adapter"
            }
        }
        val entryId = passwordObjectId(entry)
        val once = securityManager.decryptData(entry.password)
        // BackupRestoreApplier has already normalized and wrapped imported passwords once.
        // On later edits, retain the native plaintext contract instead of guessing from content.
        val nativePlaintext = if (!normalizedImport && securityManager.looksLikeMonicaCiphertext(once)) {
            readStoredEntries(databaseId).firstOrNull { it.entryId == entryId }?.let { stored ->
                JSONObject(stored.payloadJson).optString("monica_password_encoding") == "plaintext-v1"
            } == true
        } else false
        val plaintext = if (normalizedImport || nativePlaintext) once
            else decryptSensitiveValue(entry.password, "password", entry.id)
        // Shared payload builder (U4/KTD-3): converged superset key set. This writer adds the
        // monica_password_encoding contract key itself, after resolving plaintext per the existing
        // contract above — the builder never emits the marker (legacy writer must not either).
        val payload = MdbxPasswordPayloadBuilder.build(
            entry = entry,
            passwordPlain = plaintext,
            authenticatorKeyPlain = decryptSensitiveValue(entry.authenticatorKey, "authenticator_key", entry.id),
            decryptSensitiveContent = { value -> decryptSensitiveValue(value, "payment", entry.id) },
            boundNoteEntryId = resolveBoundNoteEntryId(entry),
            customFieldRows = importFields ?: customFieldDao?.getFieldsByEntryIdSync(entry.id).orEmpty()
        )
        payload.put("monica_password_encoding", "plaintext-v1")
        return EntryMutation(
            databaseId = databaseId,
            folderId = entry.mdbxFolderId,
            entryId = entryId,
            entryType = "login",
            title = entry.title,
            payloadJson = payload.toString(),
            deleted = entry.isDeleted
        )
    }

    private suspend fun secureItemMutation(item: SecureItem): EntryMutation? {
        val databaseId = item.mdbxDatabaseId ?: return null
        val prefix = secureItemPrefix(item)
        val entryId = secureItemObjectId(item)
        val payload = JSONObject()
            .put("kind", item.itemType.name.lowercase())
            .put("monica_entry_id", entryId)
            .put("room_id", item.id)
            .put("notes", item.notes)
            .put("sort_order", item.sortOrder)
            .put("is_favorite",item.isFavorite).put("created_at",item.createdAt.time)
            .put("item_data", decryptSensitiveValue(item.itemData, "item_data", item.id))
            .put("image_paths", item.imagePaths)
            .put("category_id", item.categoryId)
            .put("mdbx_folder_id", item.mdbxFolderId)
            .put("bound_password_entry_id", resolveBoundPasswordEntryId(item))
            .put("bitwarden_mode", item.bitwardenVaultId != null)
            .put("keepass_mode", item.keepassDatabaseId != null)
        return EntryMutation(
            databaseId = databaseId,
            folderId = item.mdbxFolderId,
            entryId = entryId,
            entryType = prefix,
            title = item.title,
            payloadJson = payload.toString(),
            deleted = item.isDeleted
        )
    }

    private fun passkeyMutation(passkey: PasskeyEntry): EntryMutation? {
        val databaseId = passkey.mdbxDatabaseId ?: return null
        val entryId = passkeyObjectId(passkey)
        val payload = JSONObject()
            .put("kind", "passkey")
            .put("monica_entry_id", entryId)
            .put("room_id", passkey.id)
            .put("credential_id", passkey.credentialId)
            .put("rp_id", passkey.rpId)
            .put("rp_name", passkey.rpName)
            .put("user_id", passkey.userId)
            .put("user_name", passkey.userName)
            .put("user_display_name", passkey.userDisplayName)
            .put("public_key_algorithm", passkey.publicKeyAlgorithm)
            .put("public_key", passkey.publicKey)
            .also { MdbxPasskeyPayload.putMaterial(it, PasskeyPrivateKeyStore.resolve(appContext, passkey.privateKeyAlias).orEmpty()) }
            .put("transports", passkey.transports)
            .put("aaguid", passkey.aaguid)
            .put("sign_count", passkey.signCount)
            .put("backup_eligible", passkey.backupEligible)
            .put("backup_state", passkey.backupState)
            .put("notes", passkey.notes)
            .put("passkey_mode", passkey.passkeyMode)
            .put("mdbx_folder_id", passkey.mdbxFolderId)
            .put("bitwarden_compatible", passkey.isBitwardenCompatible())
            .put("keepass_compatible", passkey.isKeePassCompatible())
        return EntryMutation(
            databaseId = databaseId,
            folderId = passkey.mdbxFolderId,
            entryId = entryId,
            entryType = "passkey",
            title = passkey.rpName.ifBlank { passkey.rpId },
            payloadJson = payload.toString(),
            deleted = false
        )
    }

    private fun decryptSensitiveValue(value: String, fieldName: String, roomId: Long): String {
        if (value.isBlank()) return value
        return runCatching {
            var current = value
            repeat(8) {
                val decoded = securityManager.decryptData(current)
                if (decoded == current) {
                    check(!securityManager.looksLikeMonicaCiphertext(current)) { "Unresolved local ciphertext" }
                    return current
                }
                current = decoded
            }
            check(!securityManager.looksLikeMonicaCiphertext(current) && securityManager.decryptData(current) == current) {
                "Local ciphertext nesting exceeds portable export limit"
            }
            current
        }.getOrElse { error ->
            throw IllegalStateException(
                "Cannot write encrypted $fieldName for Room item $roomId into MDBX2",
                error
            )
        }
    }

    private suspend fun resolveBoundNoteEntryId(entry: PasswordEntry): String? {
        val note = entry.boundNoteId?.let { secureItemDao?.getItemById(it) } ?: return null
        return note.takeIf { it.itemType == ItemType.NOTE }?.let(::secureItemObjectId)
    }

    private suspend fun resolveBoundPasswordEntryId(item: SecureItem): String? {
        if (item.itemType != ItemType.TOTP) return null
        val data = TotpDataResolver.parseStoredItemData(
            itemData = item.itemData,
            fallbackIssuer = item.title,
            decryptIfNeeded = securityManager::decryptDataIfMonicaCiphertext
        ) ?: return null
        return data.boundPasswordId
            ?.let { passwordEntryDao?.getPasswordEntryById(it) }
            ?.let(::passwordObjectId)
    }

    private fun passwordObjectId(entry: PasswordEntry): String =
        mdbxPasswordObjectId(entry)

    private fun secureItemObjectId(item: SecureItem): String = mdbxSecureItemObjectId(item)

    private fun secureItemPrefix(item: SecureItem): String = when (item.itemType) {
        ItemType.NOTE -> "note"
        ItemType.TOTP -> "totp"
        ItemType.BANK_CARD -> "card"
        ItemType.DOCUMENT -> "document-ref"
        ItemType.BILLING_ADDRESS -> "billing-address"
        ItemType.PAYMENT_ACCOUNT -> "payment-account"
        ItemType.PASSWORD -> "password"
    }

    private fun passkeyObjectId(passkey: PasskeyEntry): String =
        "passkey:${passkey.credentialId.ifBlank { passkey.id.toString() }}"

    private fun attachmentObjectId(parentEntryId: String, attachment: Attachment): String {
        val stableValue = listOf(
            parentEntryId,
            attachment.fileName,
            attachment.sha256Hex ?: attachment.localPath ?: attachment.id.toString(),
            attachment.createdAt.takeIf { it > 0L } ?: attachment.id
        ).joinToString("|")
        return "attachment:${sha256Hex(stableValue.toByteArray(Charsets.UTF_8)).take(32)}"
    }

    private fun steamMaFileObjectId(maFileJson: String): String {
        val steamId = steamField(maFileJson, "steamid", "SteamID")
        val account = steamField(maFileJson, "account_name", "accountName", "AccountName")
        val stable = steamId ?: account ?: sha256Hex(maFileJson.toByteArray(Charsets.UTF_8)).take(24)
        return "steam-mafile:$stable"
    }

    private fun steamField(json: String, vararg names: String): String? {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return null
        return names.asSequence().map { root.optString(it).trim() }.firstOrNull { it.isNotBlank() }
    }

    private fun attachmentLimits(): MdbxAttachmentContentLimits = MdbxAttachmentContentLimits(
        chunkSize = ATTACHMENT_CHUNK_BYTES.toULong(),
        maxPlaintextBytes = MAX_ATTACHMENT_BYTES.toULong()
    )

    private fun java.io.InputStream.readBytesBounded(maxBytes: Long): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(ATTACHMENT_BUFFER_BYTES)
        var total = 0L
        while (true) {
            val count = read(buffer)
            if (count <= 0) break
            total += count
            require(total <= maxBytes) { "MDBX2 attachment exceeds the supported size" }
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun newManualSyncBundleFile(): File {
        val directory = File(appContext.cacheDir, "mdbx2-manual-sync").also { target ->
            check(target.exists() || target.mkdirs()) {
                "Cannot create the MDBX2 manual sync cache directory"
            }
        }
        return File(directory, "${UUID.randomUUID()}.mdbx-sync")
    }

    private fun vaultArtifactBytes(file: File): Long =
        listOf(file, File("${file.absolutePath}-wal"))
            .sumOf { artifact -> artifact.takeIf(File::isFile)?.length() ?: 0L }

    private suspend fun readPortableAttachmentPlaintext(attachment: MdbxStoredAttachment): ByteArray {
        val storedCek = attachment.wrappedCek?.takeIf(String::isNotBlank)
            ?: error("MDBX migration attachment key is missing")
        val relativePath = "mdbx-migration-${UUID.randomUUID()}.enc"
        val encryptedFile = attachmentStorage.absolutePathOf(relativePath)
        encryptedFile.parentFile?.mkdirs()
        encryptedFile.writeBytes(attachment.blob)
        var cek: ByteArray? = null
        var conversionFailure: Throwable? = null
        return try {
            val localWrappedCek = MdbxAttachmentCekPayload.toLocalWrappedCek(
                storedValue = storedCek,
                wrapBase64 = securityManager::encryptData
            )
            cek = attachmentKeyVault.unwrap(localWrappedCek)
            attachmentStorage.openDecryptedStream(relativePath, cek).use { stream ->
                stream.readBytesBounded(MAX_ATTACHMENT_BYTES)
            }
        } catch (error: Throwable) {
            conversionFailure = error
            throw error
        } finally {
            cek?.fill(0)
            deleteTemporaryAttachmentFile(encryptedFile, conversionFailure)
        }
    }

    private fun deleteTemporaryAttachmentFile(file: File, originalFailure: Throwable?) {
        if (!file.exists() || file.delete()) return
        val cleanupFailure = IllegalStateException("Unable to remove a temporary attachment file")
        if (originalFailure == null) throw cleanupFailure
        originalFailure.addSuppressed(cleanupFailure)
    }

    private fun uniffi.mdbx_ffi.EntryRecord.logicalEntryId(): String =
        runCatching { JSONObject(payloadJson).optString("monica_entry_id").trim() }
            .getOrDefault("")
            .ifBlank { entryId }

    private fun uniffi.mdbx_ffi.EntryRecord.toStoredEntry(): MdbxStoredVaultEntry =
        MdbxStoredVaultEntry(if (MdbxUnknownEntry.isUnknown(entryType)) entryId else logicalEntryId(),
            entryType, title, payloadJson, deleted, projectId)

    private fun MdbxVault.listAllProjects(includeDeleted: Boolean = false): List<uniffi.mdbx_ffi.MdbxCollectionSummary> {
        val projects = mutableListOf<uniffi.mdbx_ffi.MdbxCollectionSummary>()
        var cursor: String? = null
        do {
            val page = listCollectionSummaries(COLLECTION_PAGE_SIZE, cursor)
            projects += page.items.filter { includeDeleted || !it.deleted }
            cursor = page.nextCursor
        } while (cursor != null)
        return projects
    }

    private fun projectTagRecords(
        vault: MdbxVault,
        projectId: String
    ): List<uniffi.mdbx_ffi.MdbxObjectLabelRecord> =
        vault.listObjectLabels(projectId)
            .filter { !it.deleted && isProjectTagPayload(it.payloadJson) }

    private fun isProjectTagPayload(payloadJson: String): Boolean =
        runCatching {
            JSONObject(payloadJson).optString("kind") == PROJECT_TAG_PAYLOAD_KIND
        }.getOrDefault(false)

    private fun projectTagPayload(tag: String): String =
        JSONObject()
            .put("kind", PROJECT_TAG_PAYLOAD_KIND)
            .put("tag", tag)
            .toString()

    private fun normalizeProjectTags(tags: List<String>): List<String> =
        tags.asSequence()
            .map { it.trim().replace(Regex("\\s+"), " ") }
            .filter(String::isNotBlank)
            .distinctBy { it.normalizedProjectTagKey() }
            .sortedWith(String.CASE_INSENSITIVE_ORDER)
            .take(MAX_PROJECT_TAGS)
            .toList()

    private fun String.normalizedProjectTagKey(): String = lowercase().trim()

    private fun listFolderEntries(
        vault: MdbxVault,
        rootProjectId: String
    ): List<MdbxStoredFolderEntry> {
        val summaries = vault.listAllProjects()
            .filterNot { it.collectionId == rootProjectId }
        val byId = summaries.associateBy { it.collectionId }
        val parentById = summaries.associate { summary ->
            val parentId = summary.groupId
                ?.trim()
                ?.takeIf { it.isNotBlank() && it != rootProjectId && it in byId }
            summary.collectionId to parentId
        }
        val pathById = mutableMapOf<String, String>()

        fun pathFor(folderId: String, visiting: MutableSet<String> = linkedSetOf()): String {
            pathById[folderId]?.let { return it }
            if (!visiting.add(folderId)) return "/$folderId"
            val parentPath = parentById[folderId]
                ?.let { parentId -> pathFor(parentId, visiting) }
                ?.takeUnless { it == "/" }
            visiting.remove(folderId)
            return (parentPath?.let { "$it/$folderId" } ?: "/$folderId")
                .also { pathById[folderId] = it }
        }

        return summaries.map { summary ->
            MdbxStoredFolderEntry(
                folderId = summary.collectionId,
                parentFolderId = parentById[summary.collectionId],
                name = summary.title,
                pathKey = pathFor(summary.collectionId),
                objectClock = summary.updatedAt.hashCode().toLong()
            )
        }.sortedWith(compareBy({ it.pathKey }, { it.name.lowercase() }, { it.folderId }))
    }

    private fun collectionDisplayPaths(
        vault: MdbxVault,
        rootProjectId: String
    ): Map<String, String> {
        val summaries = vault.listAllProjects()
        return buildMdbx2CollectionDisplayPaths(
            rootCollectionId = rootProjectId,
            rootDisplayName = strings.get(R.string.root_directory),
            nodes = summaries.map { summary ->
                Mdbx2CollectionPathNode(
                    collectionId = summary.collectionId,
                    parentCollectionId = summary.groupId,
                    title = summary.title
                )
            }
        )
    }

    private fun summarizeHistoryObjects(changes: List<MdbxCommitChangeSummary>): String {
        if (changes.isEmpty()) return ""
        val distinctObjects = changes.distinctBy { it.objectType to it.objectId }
        val objectTypes = distinctObjects.map { it.objectType.lowercase() }.distinct()
        val label = when (objectTypes.singleOrNull()) {
            "entry" -> strings.get(R.string.mdbx_ui_object_entry)
            "project" -> strings.get(R.string.folder_generic)
            "attachment" -> strings.get(R.string.attachments)
            "object-relation" -> strings.get(R.string.folder_link)
            "object-label", "object-label-assignment" -> strings.get(R.string.keepass_native_tags)
            else -> strings.get(R.string.mdbx_ui_object_generic)
        }
        return strings.get(R.string.mdbx_ui_history_object_quantity, distinctObjects.size, label)
    }

    private fun normalizeFolderParentId(parentFolderId: String?, rootProjectId: String): String? {
        val value = parentFolderId?.trim()?.takeIf { it.isNotBlank() } ?: return null
        return value.takeUnless {
            it.equals("root", ignoreCase = true) || it == rootProjectId
        }
    }

    private fun requireMutableFolderId(folderId: String, rootProjectId: String) {
        require(folderId.isNotBlank()) { "Folder ID cannot be empty" }
        require(folderId != rootProjectId && !folderId.equals("root", ignoreCase = true)) {
            "The MDBX2 root collection cannot be modified as a folder"
        }
    }

    private fun topologicallySortedFolders(
        folders: List<MdbxMigrationFolderPlan>
    ): List<MdbxMigrationFolderPlan> {
        val byId = folders.associateBy { it.sourceFolderId }
        require(byId.size == folders.size) { "Migration folder IDs must be unique" }
        val state = mutableMapOf<String, Int>()
        val sorted = mutableListOf<MdbxMigrationFolderPlan>()

        fun visit(folder: MdbxMigrationFolderPlan) {
            when (state[folder.sourceFolderId]) {
                1 -> error("Migration folder hierarchy contains a cycle at ${folder.sourceFolderId}")
                2 -> return
            }
            state[folder.sourceFolderId] = 1
            folder.sourceParentFolderId.normalizedMigrationParentId()?.let { parentId ->
                val parent = byId[parentId]
                    ?: error("Migration parent folder is missing: $parentId")
                visit(parent)
            }
            state[folder.sourceFolderId] = 2
            sorted += folder
        }

        folders.forEach(::visit)
        return sorted
    }

    private fun String?.normalizedMigrationParentId(): String? {
        val value = this?.trim()?.takeIf { it.isNotBlank() } ?: return null
        return value.takeUnless { it.equals("root", ignoreCase = true) }
    }

    private fun snapshotDeviceContext(): MdbxDeviceContext = MdbxDeviceContext(
        assurance = MdbxDeviceAssurance.STANDARD,
        secureClipboardAvailable = true,
        screenCaptureProtectionAvailable = true,
        secureTempFilesAvailable = true
    )

    private fun uniffi.mdbx_ffi.MdbxManagedSnapshotSummary.toRepositorySummary(): MdbxSnapshotSummary =
        MdbxSnapshotSummary(
            snapshotId = snapshotId,
            baseCommitId = baseCommitId,
            name = name,
            snapshotType = if (kind == MdbxSnapshotKind.AUTOMATIC) "auto" else "manual",
            isFull = isFull,
            payloadBytes = payloadBytes.toLong(),
            createdAt = createdAt,
            createdByDeviceId = createdByDeviceId,
            autoPrune = autoPrune,
            integrityOk = integrityOk
        )

    private fun MdbxSnapshotStructureNode.toRepositoryNode(
        rootIds: Set<String>
    ): MdbxStructureNode? {
        if (nodeType.equals("folder", ignoreCase = true) && id in rootIds) return null
        val parentIsRoot = parentId != null && parentId in rootIds
        return MdbxStructureNode(
            id = id,
            parentId = parentId?.takeUnless { it in rootIds },
            name = name,
            type = if (nodeType.equals("folder", ignoreCase = true)) {
                MdbxStructureNodeType.FOLDER
            } else {
                MdbxStructureNodeType.ENTRY
            },
            path = if (parentIsRoot) path.substringAfter('/', name) else path,
            status = when (status.lowercase()) {
                "added" -> MdbxStructureNodeStatus.ADDED
                "removed" -> MdbxStructureNodeStatus.REMOVED
                "modified" -> MdbxStructureNodeStatus.MODIFIED
                else -> MdbxStructureNodeStatus.UNCHANGED
            },
            childCount = childCount.toInt(),
            metadata = metadata
        )
    }

    private fun toRepositoryDiagnostic(issue: NativeMdbxHealthIssue): MdbxHealthIssueDiagnostic =
        MdbxHealthIssueDiagnostic(
            severity = when (issue.severity) {
                NativeMdbxHealthIssueSeverity.INFO -> MdbxHealthSeverity.INFO
                NativeMdbxHealthIssueSeverity.WARNING -> MdbxHealthSeverity.WARNING
                NativeMdbxHealthIssueSeverity.ERROR -> MdbxHealthSeverity.ERROR
                NativeMdbxHealthIssueSeverity.CRITICAL -> MdbxHealthSeverity.CRITICAL
            },
            category = issue.category,
            description = issue.description
        )

    private fun toRepositoryItem(item: NativeMdbxHealthRepairItem): MdbxHealthRepairItem =
        MdbxHealthRepairItem(
            repairId = item.repairId,
            kind = when (item.kind) {
                NativeMdbxHealthRepairItemKind.MISSING_TOMBSTONE ->
                    MdbxHealthRepairItemKind.MISSING_TOMBSTONE
                NativeMdbxHealthRepairItemKind.DUPLICATE_TOMBSTONES ->
                    MdbxHealthRepairItemKind.DUPLICATE_TOMBSTONES
                NativeMdbxHealthRepairItemKind.ACTIVE_OBJECT_TOMBSTONE_CONFLICT ->
                    MdbxHealthRepairItemKind.ACTIVE_OBJECT_TOMBSTONE_CONFLICT
            },
            objectType = item.objectType,
            objectId = item.objectId,
            tombstoneCount = item.tombstoneCount.toDiagnosticInt()
        )

    private fun toRepositoryPlan(plan: NativeMdbxHealthRepairPlan): MdbxHealthRepairPlan =
        MdbxHealthRepairPlan(
            token = plan.token,
            automaticItems = plan.automaticItems.map(::toRepositoryItem),
            conflictItems = plan.conflictItems.map(::toRepositoryItem),
            blockers = plan.blockers.map { blocker ->
                MdbxHealthRepairBlocker(
                    category = blocker.category,
                    description = blocker.description
                )
            },
            canApply = plan.canApply
        )

    private fun toNativeChoice(choice: MdbxHealthRepairChoice): NativeMdbxHealthRepairChoice =
        when (choice) {
            MdbxHealthRepairChoice.KEEP_CONTENT -> NativeMdbxHealthRepairChoice.KEEP_CONTENT
            MdbxHealthRepairChoice.DELETE_OBJECT -> NativeMdbxHealthRepairChoice.DELETE_OBJECT
            MdbxHealthRepairChoice.CANCEL -> NativeMdbxHealthRepairChoice.CANCEL
        }

    private fun toRepositoryResult(
        result: NativeMdbxHealthRepairApplyResult
    ): MdbxHealthRepairApplyResult =
        MdbxHealthRepairApplyResult(
            status = when (result.status) {
                NativeMdbxHealthRepairStatus.APPLIED -> MdbxHealthRepairStatus.APPLIED
                NativeMdbxHealthRepairStatus.CANCELLED -> MdbxHealthRepairStatus.CANCELLED
                NativeMdbxHealthRepairStatus.NO_CHANGES -> MdbxHealthRepairStatus.NO_CHANGES
            },
            snapshotId = result.snapshotId,
            commitId = result.commitId,
            repairedCount = result.repairedCount.toDiagnosticInt(),
            alreadyCommitted = result.alreadyCommitted,
            healthy = result.health.healthy,
            remainingIssues = result.health.issues.map(::toRepositoryDiagnostic)
        )

    private fun ULong.toDiagnosticInt(): Int = coerceAtMost(Int.MAX_VALUE.toULong()).toInt()

    private fun ULong.toDiagnosticLong(): Long = coerceAtMost(Long.MAX_VALUE.toULong()).toLong()

    private data class EntryMutation(
        val databaseId: Long,
        val folderId: String?,
        val entryId: String,
        val entryType: String,
        val title: String,
        val payloadJson: String,
        val deleted: Boolean
    )

    private data class AttachmentFingerprint(
        val parentEntryId: String,
        val fileName: String,
        val mimeType: String,
        val size: Long,
        val sha256: String
    )

    companion object {
        // Keep only the last fully checked revision. No payloads, passwords or key material.
        @Volatile private var cleanRemoteRevision: Pair<Long, uniffi.mdbx_ffi.MdbxVaultRevision>? = null
        private const val MIGRATION_BATCH_SIZE = 100
        private const val STEAM_MAFILE_ENTRY_TYPE = "steam-mafile"
        private const val DEFAULT_MIME_TYPE = "application/octet-stream"
        private val attachmentFingerprintComparator = compareBy<AttachmentFingerprint>(
            AttachmentFingerprint::parentEntryId,
            AttachmentFingerprint::fileName,
            AttachmentFingerprint::mimeType,
            AttachmentFingerprint::size,
            AttachmentFingerprint::sha256
        )
        private const val COLLECTION_PAGE_SIZE = 200u
        private const val HISTORY_PAGE_SIZE = 100
        private const val MAX_HISTORY_ITEMS = 120
        private const val PENDING_SYNC_PAGE_SIZE = 100
        private const val MAX_PENDING_SYNC_ITEMS = 1_000
        private const val MAX_DIAGNOSTIC_ISSUE_PREVIEW = 3
        private const val SNAPSHOT_PAGE_SIZE = 100
        private const val MAX_SNAPSHOT_ITEMS = 200
        private const val MAX_CONFLICT_PAGE_SIZE = 50
        private const val MAX_CONFLICT_ITEMS = 100
        private const val MAX_PROJECT_TAGS = 64
        private const val PROJECT_TAG_PAYLOAD_KIND = "monica-project-tag"
        private const val PROJECT_TAG_PAYLOAD_SCHEMA_VERSION = 1u
        private const val MDBX2_MANUAL_SYNC_PAYLOAD_FORMAT = "mdbx2-authenticated-complete-v1"
        private const val MAX_MANUAL_SYNC_BUNDLE_BYTES = 32L * 1024L * 1024L
        private const val MAX_MANUAL_SYNC_BASE64_CHARACTERS = 44_739_248
        private const val MAX_METADATA_BENCHMARK_OPERATIONS = 500
        private const val SHORT_ID_LENGTH = 8
        private const val ATTACHMENT_CHUNK_BYTES = 256L * 1024L
        private const val ATTACHMENT_BUFFER_BYTES = 8 * 1024
        private const val MAX_ATTACHMENT_BYTES = 64L * 1024L * 1024L
    }
}
