package takagi.ru.monica.credentialexchange

import takagi.ru.monica.bitwarden.BitwardenVaultLabels
import takagi.ru.monica.repository.MdbxPasskeyPayload


import takagi.ru.monica.repository.readMdbxSshKeyData
import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONObject
import takagi.ru.monica.R
import takagi.ru.monica.attachments.AttachmentContainer
import takagi.ru.monica.attachments.model.AttachmentOwner
import takagi.ru.monica.attachments.model.AttachmentSource
import takagi.ru.monica.bitwarden.repository.BitwardenRepository
import takagi.ru.monica.bitwarden.sync.BitwardenMutationSyncBridge
import takagi.ru.monica.data.*
import takagi.ru.monica.passkey.PasskeyCredentialIdCodec
import takagi.ru.monica.passkey.PasskeyPrivateKeyStore
import takagi.ru.monica.repository.*
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.utils.*
import takagi.ru.monica.transfer.*

/** One import session. New rows are scoped to a destination and native writes are awaited. */
class ImportDestinationWriter(
    private val context: Context,
    val destination: ImportDestination,
    private val passwords: PasswordRepository,
    private val secureItems: SecureItemRepository,
    private val progress: TransferProgressReporter = TransferProgressReporter.None,
    private val destinationFolder: String? = null,
) {
    private val database = PasswordDatabase.getDatabase(context)
    private val strings = AppLocaleStringResolver(context)
    private val security = SecurityManager(context)
    private val mdbx by lazy { MdbxRepositoryFactory.create(context, database, security) }
    private val passwordWriter get() = passwords
    private val secureItemWriter get() = secureItems
    // Imported rows are provisional until finish() acknowledges a native batch. Private keys
    // still go through the normal protected-key store, but no per-row native write is started.
    private val passkeys by lazy { PasskeyRepository(database.passkeyDao(), context = context) }
    private val keepassService by lazy { KeePassKdbxService(context, database.localKeePassDatabaseDao(), security) }
    private val keepass by lazy { KeePassCompatibilityBridge(KeePassWorkspaceRepository(keepassService)) }
    private val resumeStore = MdbxImportResumeStore(context)
    private var resumeId = java.util.UUID.randomUUID().toString()
    private var resumeSource: String? = null
    private var definitivelyRejected = false
    private suspend fun importRows(): List<MdbxImportResumeStore.Row> = buildList {
        for (ids in passwordIds.chunked(500)) {
            val rows = database.passwordEntryDao().getPasswordsByIds(ids).associateBy { it.id }
            val fields = database.customFieldDao().getFieldsByEntryIds(ids).groupBy { it.entryId }
            for (id in ids) {
                val row = rows.getValue(id)
                check(row.mdbxDatabaseId == destination.databaseId)
                val orderedFields = fields[id].orEmpty().sortedBy { it.id }
                add(MdbxImportResumeStore.Row("password", id, mdbxPasswordObjectId(row),
                    MdbxOperationJournal.digest(row.toString() + orderedFields.toString())))
            }
        }
        for (id in secureItemIds) {
            val row = requireNotNull(database.secureItemDao().getItemById(id))
            check(row.mdbxDatabaseId == destination.databaseId)
            add(MdbxImportResumeStore.Row("secure", id, mdbxSecureItemObjectId(row), MdbxOperationJournal.digest(row.toString())))
        }
        for (id in passkeyIds) {
            val row = requireNotNull(database.passkeyDao().getPasskeyByRecordId(id))
            check(row.mdbxDatabaseId == destination.databaseId)
            add(MdbxImportResumeStore.Row("passkey", id, "passkey:${row.credentialId}", MdbxOperationJournal.digest(row.toString())))
        }
    }
    private suspend fun checkpointImport() {
        val id = destination.mdbxId ?: return
        if (passwordIds.isEmpty() && secureItemIds.isEmpty() && passkeyIds.isEmpty()) return
        val source = MdbxOperationJournal.source(requireNotNull(database.localMdbxDatabaseDao().getDatabaseById(id)))
        check(resumeSource == null || resumeSource == source) { "The import destination changed" }
        resumeSource = source
        if (resumeStore.exists(resumeId)) {
            val previous = resumeStore.read(resumeId)
            check(previous.source == source)
            val current = importRows().associateBy { it.kind to it.id }
            previous.rows.filterNot { when (it.kind) {
                "password" -> it.id in committedPasswords
                "secure" -> it.id in committedSecureItems
                "passkey" -> it.id in committedPasskeys
                else -> error("Unsupported import record")
            } }.forEach { check(current[it.kind to it.id] == it) { "An import staging record changed; original recovery material was retained" } }
            resumeStore.acknowledge(resumeId, committedPasswords, committedSecureItems, committedPasskeys)
        } else resumeStore.write(MdbxImportResumeStore.Intent(resumeId, id, source,
            passwordIds.toList(), secureItemIds.toList(), passkeyIds.toList(),
            committedPasswords.toList(), committedSecureItems.toList(), committedPasskeys.toList(),
            touchedPasswordIds.toList(), touchedSecureItemIds.toList(), importRows()))
    }
    private val passwordIds = linkedSetOf<Long>()
    private val secureItemIds = linkedSetOf<Long>()
    private val passkeyIds = linkedSetOf<Long>()
    private val committedPasswords = mutableSetOf<Long>()
    private val committedSecureItems = mutableSetOf<Long>()
    private val committedPasskeys = mutableSetOf<Long>()
    private val touchedPasswordIds = linkedSetOf<Long>()
    private val touchedSecureItemIds = linkedSetOf<Long>()
    var supplementalFailures = 0
        private set
    fun recordSupplementalFailure() { supplementalFailures++ }
    fun trackPassword(id: Long) { touchedPasswordIds += id }
    fun trackSecureItem(id: Long) { touchedSecureItemIds += id }
    val uncommittedPasswordCount get() = (passwordIds - committedPasswords).size
    val uncommittedSecureItemCount get() = (secureItemIds - committedSecureItems).size
    val uncommittedPasskeyCount get() = (passkeyIds - committedPasskeys).size
    private var nativePasswords = emptyList<KeePassEntryData>()
    private var nativePasskeys = emptyList<PasskeyEntry>()
    private var nativeMdbxPasswordsByTitle = emptyMap<String, List<Pair<PasswordEntry, List<CustomField>>>>()
    private val nativeMdbxPasswordProjections = mutableMapOf<Pair<String, Boolean>, PasswordEntry>()
    private val stagedMdbxPasswordsByTitle = mutableMapOf<String, MutableList<PasswordEntry>>()
    private val pendingPasswordFields = mutableMapOf<Long, List<Triple<String, String, Boolean>>>()
    val acceptsDeletedRecords get() = destination.kind in setOf(ImportDestinationKind.LOCAL, ImportDestinationKind.MDBX)
    private var knownNativeTokens: MutableList<takagi.ru.monica.data.NativeApiToken>? = null
    val isBitwarden get() = destination.bitwardenId != null

    private var passwordDestinationChecked = false

    private suspend fun checkPasswordDestination() {
        val id = destination.mdbxId ?: return
        if (passwordDestinationChecked) return
        val dao = database.localMdbxDatabaseDao()
        val source = checkNotNull(dao.getDatabaseById(id)) { strings.get(R.string.exchange_destination_unavailable) }
        if (source.engineTypeEnum == MdbxEngineType.RUST_MDBX2) {
            try {
                Mdbx2VaultSessionExecutor(context, dao, security).withNativeReadVault(id) { _, vault ->
                    val root = Mdbx2VaultSessionExecutor.rootProjectId(vault.info().vaultId)
                    vault.requireReadablePasswordDestination(root, destinationFolder)
                }
            } catch (denied: MdbxDisclosureDeniedException) {
                throw IllegalStateException(strings.get(R.string.mdbx_password_disclosure_denied), denied)
            }
        }
        passwordDestinationChecked = true
    }

    suspend fun validate(includesPasswords: Boolean = false) = withContext(Dispatchers.IO) {
        when (destination.kind) {
            ImportDestinationKind.LOCAL -> Unit
            ImportDestinationKind.KEEPASS -> {
                check(database.localKeePassDatabaseDao().getDatabaseById(destination.databaseId) != null) {
                    strings.get(R.string.exchange_destination_unavailable)
                }
                check(!keepass.isDatabaseReadOnly(destination.databaseId)) {
                    strings.get(R.string.exchange_destination_readonly)
                }
                nativePasswords = keepass.loadLegacyWorkspace(destination.databaseId).getOrThrow().passwords.filterNot { it.isInRecycleBin }
                nativePasskeys = KeePassWorkspaceRepository(keepassService).readPasskeyEntries(destination.databaseId).getOrThrow()
                Unit
            }
            ImportDestinationKind.MDBX -> {
                check(database.localMdbxDatabaseDao().getDatabaseById(destination.databaseId) != null) {
                    strings.get(R.string.exchange_destination_unavailable)
                }
                resumeSource = MdbxOperationJournal.source(requireNotNull(database.localMdbxDatabaseDao().getDatabaseById(destination.databaseId)))
                check(resumeStore.list(destination.databaseId).isEmpty()) { "An interrupted import needs to be retried from database management first" }
                if (includesPasswords) checkPasswordDestination()
                val nativeEntries = mdbx.readStoredEntries(destination.databaseId)
                nativeMdbxPasswordProjections.clear()
                if (nativeEntries.any { it.entryType == "login" }) {
                    for (row in database.passwordEntryDao().getMdbxImportProjections(destination.databaseId)) {
                        val key = requireNotNull(row.replicaGroupId) to row.isDeleted
                        nativeMdbxPasswordProjections.putIfAbsent(key, row)
                    }
                }
                nativeMdbxPasswordsByTitle = nativeEntries.filter { it.entryType == "login" }.map { stored ->
                    val data = JSONObject(stored.payloadJson)
                    val projection = PasswordEntry(title = stored.title, username = data.optString("username"),
                        website = data.optString("website"), password = security.encryptData(data.getString("password_plain")),
                        notes = data.optString("notes"), appPackageName = data.optString("app_package_name"),
                        appName = data.optString("app_name"), loginType = data.optString("login_type", "PASSWORD"),
                        sshKeyData = data.readMdbxSshKeyData(),
                        mdbxDatabaseId = destination.databaseId, replicaGroupId = stored.entryId,
                        mdbxNativeRef = stored.nativeRef, isDeleted = stored.deleted,
                        mdbxFolderId = data.optString("mdbx_folder_id").takeUnless { it.isBlank() || it == "null" },
                        authenticatorKey = data.optString("authenticator_key").takeIf { it.isNotEmpty() }
                            ?.let(security::encryptData).orEmpty())
                        .let { MdbxPasswordContentFields.readInto(data, it) }
                    val fields = data.optJSONArray("custom_fields")
                    projection to (0 until (fields?.length() ?: 0)).map { index ->
                        val field = fields!!.getJSONObject(index)
                        CustomField(entryId = 0, title = field.getString("title"), value = field.getString("value"),
                            isProtected = field.optBoolean("is_protected"), sortOrder = field.optInt("sort_order", index))
                    }
                }.groupBy { (entry, _) -> PasswordImportDuplicateResolver.normalize(entry.title) }
                nativePasskeys = nativeEntries.filter { !it.deleted && it.entryType == "passkey" }.map { stored ->
                    val data = JSONObject(stored.payloadJson)
                    PasskeyEntry(credentialId = data.getString("credential_id"), rpId = data.getString("rp_id"),
                        rpName = data.optString("rp_name", stored.title), userId = data.getString("user_id"),
                        userName = data.optString("user_name"), userDisplayName = data.optString("user_display_name"),
                        publicKeyAlgorithm = data.optInt("public_key_algorithm", -7), publicKey = data.optString("public_key"),
                        privateKeyAlias = MdbxPasskeyPayload.material(data), signCount = data.optLong("sign_count"),
                        backupEligible = takagi.ru.monica.passkey.PasskeyBackupFlags.readBoolean(data, "backup_eligible"),
                        backupState = takagi.ru.monica.passkey.PasskeyBackupFlags.readBoolean(data, "backup_state"),
                        mdbxDatabaseId = destination.databaseId)
                }
                Unit
            }
            ImportDestinationKind.BITWARDEN -> {
                val vault = database.bitwardenVaultDao().getVaultById(destination.databaseId)
                check(vault?.isConnected == true && BitwardenRepository.getInstance(context).isVaultUnlocked(destination.databaseId)) {
                    strings.get(R.string.exchange_destination_unlock)
                }
            }
        }
    }

    suspend fun findPassword(snapshot: ImportedPasswordSnapshot, importedFields: List<CustomFieldBackupEntry> = emptyList(),
        isDeleted: Boolean = false): PasswordEntry? {
        val expectedFields = importedFields.map { Triple(it.title, it.value, it.isProtected) }
        val title = PasswordImportDuplicateResolver.normalize(snapshot.title)
        if (destination.mdbxId != null) {
            nativeMdbxPasswordsByTitle[title].orEmpty().firstOrNull { (entry, fields) ->
                entry.isDeleted == isDeleted && PasswordImportDuplicateResolver.matches(entry, snapshot, security) &&
                    fields.sortedBy { it.sortOrder }.map { Triple(it.title, it.value, it.isProtected) } == expectedFields
            }?.let { (entry, fields) ->
                val key = requireNotNull(entry.replicaGroupId) to entry.isDeleted
                nativeMdbxPasswordProjections[key]?.let { return it }
                // Restore only the local projection, atomically with its fields.
                val restored = database.withTransaction {
                    val dao = database.passwordEntryDao()
                    dao.findMdbxImportProjection(destination.databaseId, key.first, key.second)?.let { return@withTransaction it }
                    val id = dao.insertPasswordEntry(entry)
                    fields.forEach { field -> database.customFieldDao().insert(field.copy(entryId = id)) }
                    entry.copy(id = id)
                }
                nativeMdbxPasswordProjections[key] = restored
                return restored
            }
            return stagedMdbxPasswordsByTitle[title].orEmpty().firstOrNull { entry ->
                entry.isDeleted == isDeleted && pendingPasswordFields[entry.id] == expectedFields &&
                    PasswordImportDuplicateResolver.matches(entry, snapshot, security)
            }
        }
        PasswordImportDuplicateResolver.findMatchingEntry(passwords, security, snapshot,
            localOnly = destination.kind == ImportDestinationKind.LOCAL,
            includeCandidate = { entry ->
                destination.contains(entry) && entry.isDeleted == isDeleted &&
                    (pendingPasswordFields[entry.id]
                        ?: database.customFieldDao().getFieldsByEntryIds(listOf(entry.id)).sortedBy { it.sortOrder }
                            .map { Triple(it.title, it.value, it.isProtected) }) == expectedFields
            },
            deletedOnly = isDeleted)?.let { return it }
        if (isDeleted) return null
        // Native KDBX entries may not have a Room projection yet. Reuse their UUID instead of
        // duplicating an already existing credential in the actual file.
        val native = nativePasswords.firstOrNull { entry ->
            PasswordImportDuplicateResolver.matches(entry.toPasswordProjection(), snapshot, security) &&
                entry.customFields.sortedBy { it.sortOrder }.map { Triple(it.title, it.value, it.isProtected) } == expectedFields
        } ?: return null
        val projection = native.toPasswordProjection().copy(password = security.encryptData(native.password))
        val id = passwords.insertPasswordEntry(projection)
        native.customFields.forEach { field -> database.customFieldDao().insert(CustomField(
            entryId = id, title = field.title, value = field.value, isProtected = field.isProtected, sortOrder = field.sortOrder)) }
        return projection.copy(id = id)
    }

    private fun KeePassEntryData.toPasswordProjection() = PasswordEntry(
        title = title, username = username, website = url, password = password, notes = notes,
        authenticatorKey = authenticatorKey.takeIf { it.isNotBlank() }?.let(security::encryptData).orEmpty(),
        appPackageName = appPackageName, appName = appName, email = email, phone = phone,
        addressLine = addressLine, city = city, state = state, zipCode = zipCode, country = country,
        creditCardNumber = creditCardNumber, creditCardHolder = creditCardHolder,
        creditCardExpiry = creditCardExpiry, creditCardCVV = creditCardCVV,
        keepassDatabaseId = destination.keepassId, keepassEntryUuid = entryUuid,
        keepassGroupPath = groupPath, keepassGroupUuid = groupUuid, loginType = loginType,
        ssoProvider = ssoProvider, ssoRefEntryId = ssoRefEntryId, wifiMetadata = wifiMetadata, sshKeyData = sshKeyData,
    )

    suspend fun findPasskey(entry: PasskeyEntry): PasskeyEntry? = (database.passkeyDao()
        .getPasskeysByRpIdSync(entry.rpId) + nativePasskeys).firstOrNull {
            destination.contains(it) && (destination.mdbxId == null || it.mdbxNativeRef != null || it in nativePasskeys || it.id in passkeyIds) && it.rpId == entry.rpId && PasskeyCredentialIdCodec.normalize(it.credentialId) ==
                PasskeyCredentialIdCodec.normalize(entry.credentialId)
        }

    fun canImportSecureItem(type: ItemType) = destination.supportsWalletItem(type)

    fun canImportPasskey(entry: PasskeyEntry): Boolean =
        (destination.bitwardenId == null || !PasskeyPrivateKeyStore.containsBlobs(entry.privateKeyAlias)) &&
            PasskeyPrivateKeyStore.hasUsablePrivateKey(context, entry.privateKeyAlias) &&
            (destination.bitwardenId == null || (entry.publicKeyAlgorithm in takagi.ru.monica.passkey.PasskeyAlgorithms.bitwardenCurves && entry.backupEligible != false))

    suspend fun insertPassword(entry: PasswordEntry, importedFields: List<CustomFieldBackupEntry> = emptyList()): Long {
        val staged = destination.password(entry).copy(
            categoryId = destinationFolder?.toLongOrNull().takeIf { destination.kind == ImportDestinationKind.LOCAL },
            keepassGroupPath = destinationFolder.takeIf { destination.keepassId != null },
            mdbxFolderId = destinationFolder.takeIf { destination.mdbxId != null },
        )
        // Only this importer owns provisional new identities; ordinary saves use native editors.
        val id = if (destination.mdbxId != null) {
            checkPasswordDestination()
            database.passwordEntryDao().insertPasswordEntry(staged)
        } else passwordWriter.insertPasswordEntry(staged)
        check(id > 0)
        pendingPasswordFields[id] = importedFields.map { field -> Triple(field.title, field.value, field.isProtected) }
        if (destination.mdbxId != null) {
            val normalizedTitle = PasswordImportDuplicateResolver.normalize(staged.title)
            stagedMdbxPasswordsByTitle.getOrPut(normalizedTitle) { mutableListOf() }.add(staged.copy(id = id))
        }
        passwordIds += id
        touchedPasswordIds += id
        if (destination.keepassId == null && destination.mdbxId == null) committedPasswords += id
        return id
    }

    suspend fun insertSecureItem(entry: SecureItem): Long = destination.secureItem(entry).copy(
        categoryId = destinationFolder?.toLongOrNull().takeIf { destination.kind == ImportDestinationKind.LOCAL },
        keepassGroupPath = destinationFolder.takeIf { destination.keepassId != null },
        mdbxFolderId = destinationFolder.takeIf { destination.mdbxId != null },
    ).let { staged ->
        if (destination.mdbxId != null) database.secureItemDao().insertItem(staged)
        else secureItemWriter.insertItem(staged)
    }.also {
        check(it > 0)
        secureItemIds += it
        touchedSecureItemIds += it
        if (destination.keepassId == null && destination.mdbxId == null) committedSecureItems += it
    }

    suspend fun insertPasskey(entry: PasskeyEntry) {
        val mapped = destination.passkey(entry)
        val id = if (destination.mdbxId != null) {
            check(findPasskey(mapped) == null) { "Target already contains this Passkey" }
            database.passkeyDao().insertCopy(PasskeyPrivateKeyStore.protectPasskey(context, mapped))
        } else {
            passkeys.savePasskey(mapped)
            findPasskey(mapped)?.id ?: error("Imported passkey was not persisted")
        }
        passkeyIds += id
        if (destination.keepassId == null && destination.mdbxId == null) committedPasskeys += id
    }

    fun isNewPassword(id: Long) = id in passwordIds

    suspend fun updateNewPassword(entry: PasswordEntry) {
        check(entry.id in passwordIds)
        if (destination.mdbxId != null && entry.id !in committedPasswords) {
            val staged = requireNotNull(database.passwordEntryDao().getPasswordEntryById(entry.id))
            check(staged.mdbxDatabaseId == destination.mdbxId && staged.mdbxNativeRef == null && entry.mdbxNativeRef == null)
            check(staged.replicaGroupId == entry.replicaGroupId)
            database.passwordEntryDao().updatePasswordEntry(entry)
        } else if (destination.mdbxId != null) {
            val current = mdbx.loadNativePassword(entry)
            mdbx.saveNativePasswords(listOf(entry.copy(mdbxNativeRef = current.mdbxNativeRef)))
        } else passwordWriter.updatePasswordEntry(entry)
    }

    suspend fun insertSteam(payload: takagi.ru.monica.steam.importer.SteamMaFilePayload) {
        when (destination.kind) {
            ImportDestinationKind.LOCAL -> takagi.ru.monica.steam.data.SteamAccountRepository(
                takagi.ru.monica.steam.data.SteamDatabase.getDatabase(context).steamAccountDao(), security
            ).upsertFromMaFile(payload)
            ImportDestinationKind.KEEPASS -> takagi.ru.monica.steam.data.SteamKeePassAccountStore(keepassService)
                .upsertPayload(destination.databaseId, payload)
            ImportDestinationKind.MDBX -> takagi.ru.monica.steam.data.SteamMdbxAccountStore(mdbx)
                .upsertPayload(destination.databaseId, payload)
            ImportDestinationKind.BITWARDEN -> takagi.ru.monica.steam.data.SteamBitwardenAccountStore(
                database, BitwardenRepository.getInstance(context), AttachmentContainer.facade(context)
            ).upsertPayload(destination.databaseId, payload)
        }
    }

    /** null means unsupported, false means already present, true means a new native record committed. */
    suspend fun insertNativeToken(token: NativeTokenBackup): Boolean? {
        val id = destination.mdbxId ?: return null
        val record = database.localMdbxDatabaseDao().getDatabaseById(id) ?: return null
        if (record.engineTypeEnum != MdbxEngineType.RUST_MDBX2) return null
        takagi.ru.monica.transfer.NativeTokenBackupAssets.validate(listOf(token))
        // Validate the entire incoming set even on dedup, so damaged backups never report success.
        val uploads = token.attachments.map { it.upload() }
        uploads.forEach { upload -> upload.open().use { /* open authenticates size and hash */ } }
        val repository = Mdbx2Repository(context, database.localMdbxDatabaseDao(), security)
        val existing = knownNativeTokens ?: repository.listNativeApiTokens(id).map { summary ->
            repository.readNativeApiToken(summary)
        }.toMutableList().also { knownNativeTokens = it }
        fun same(a: String, b: String) = kotlinx.serialization.json.Json.parseToJsonElement(a) ==
            kotlinx.serialization.json.Json.parseToJsonElement(b)
        val incomingAssets = token.attachments.map { listOf(it.fileName, it.mimeType, it.size.toString(), it.sha256.lowercase()) }.sortedBy { it.joinToString("\u0000") }
        val duplicate = existing.firstOrNull { value -> value.summary.title == token.title && value.summary.isFavorite == token.favorite &&
            same(value.payload, token.payload) && same(value.extras?.payload ?: ApiTokenMetadata.empty(), token.metadata) &&
            value.attachments.map { listOf(it.fileName, it.mimeType, it.size.toString(), it.sha256.lowercase()) }.sortedBy { it.joinToString("\u0000") } == incomingAssets }
        if (duplicate != null) {
            duplicate.attachments.forEach { repository.readNativeApiTokenAttachment(duplicate, it.id).fill(0) }
            return false
        }
        withContext(NonCancellable) {
            val saved = repository.saveNativeApiToken(id, null, token.title, token.payload,
                isFavorite = token.favorite, metadata = token.metadata, uploads = uploads)
            existing += repository.readNativeApiToken(saved)
        }
        return true
    }

    suspend fun finish() = withContext(Dispatchers.IO) {
        try { checkpointImport() }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { supplementalFailures++; return@withContext }
        val newPasswords = (passwordIds - committedPasswords).chunked(500).flatMap { ids ->
            val byId = database.passwordEntryDao().getPasswordsByIds(ids).associateBy { it.id }
            ids.mapNotNull(byId::get)
        }
        val newSecureItems = (secureItemIds - committedSecureItems).mapNotNull { database.secureItemDao().getItemById(it) }
        val newPasskeys = (passkeyIds - committedPasskeys).mapNotNull { database.passkeyDao().getPasskeyByRecordId(it) }
        destination.keepassId?.let { id ->
            if (newPasswords.isNotEmpty()) attemptBatch {
                val customFields = passwordIds.toList().chunked(500)
                    .flatMap { database.customFieldDao().getFieldsByEntryIds(it) }
                    .groupBy { it.entryId }.mapValues { (_, fields) -> fields.map {
                        KeePassCustomFieldData(it.title, it.value, it.isProtected, it.sortOrder)
                    } }
                keepass.upsertLegacyPasswordEntries(id, newPasswords,
                    resolvePassword = { security.decryptDataIfMonicaCiphertext(it.password) },
                    forceSyncWrite = true, customFieldsByEntryId = customFields).getOrThrow()
                committedPasswords += passwordIds
            }
            if (newSecureItems.isNotEmpty()) attemptBatch {
                keepass.upsertLegacySecureItems(id, newSecureItems, forceSyncWrite = true).getOrThrow()
                committedSecureItems += secureItemIds
            }
            if (newPasskeys.isNotEmpty()) attemptBatch {
                keepass.upsertLegacyPasskeys(id, newPasskeys).getOrThrow()
                committedPasskeys += passkeyIds
            }
            // Metadata for failed native batches is not a successful import.
            discardUncommitted()
            val attachments = AttachmentContainer.facade(context)
            for (entryId in touchedPasswordIds) {
                val entry = passwords.getPasswordEntryById(entryId) ?: continue
                val uuid = entry.keepassEntryUuid ?: continue
                attemptSupplement {
                    attachments.copyAttachmentsToKeePassEntry(entry.id, entry.id, id, uuid)
                }
            }
            for (itemId in touchedSecureItemIds) {
                val item = database.secureItemDao().getItemById(itemId) ?: continue
                val uuid = item.keepassEntryUuid ?: continue
                val owner = AttachmentOwner.secureItem(item.id)
                for (attachment in attachments.list(owner).filter { it.sourceEnum == AttachmentSource.LOCAL }) attemptSupplement {
                    val bytes = attachments.readAttachmentBytes(attachment.id, maxBytes = 64 * 1024 * 1024)
                    try {
                        attachments.addInlineAttachment(takagi.ru.monica.attachments.facade.AttachmentFacade.InlineUploadRequest(
                            owner = owner, source = AttachmentSource.KEEPASS,
                            fileName = attachment.fileName, mimeType = attachment.mimeType,
                            bytes = bytes, isPlusActivated = SettingsManager(context).settingsFlow.first().isPlusActivated,
                            kdbxSoftLimitAccepted = false,
                            keepassContext = takagi.ru.monica.attachments.facade.AttachmentFacade.KeePassContext(id, uuid)))
                        attachments.forgetLocalAttachment(attachment.id)
                    } finally { bytes.fill(0) }
                }
            }
        }
        destination.mdbxId?.let { id ->
            val passwordsByObject = newPasswords.associateBy(::mdbxPasswordObjectId)
            val secureItemsByObject = newSecureItems.associateBy(::mdbxSecureItemObjectId)
            val passkeysByObject = newPasskeys.associateBy { "passkey:${it.credentialId}" }
            val total = (passwordIds.size + secureItemIds.size + passkeyIds.size).toLong()
            progress.report(TransferProgress(TransferPhase.WRITING, total = total))
            attemptSupplement(countFailure = {
                // The result already counts each uncommitted row. Only add a
                // separate error for a failure after every row was committed.
                uncommittedPasswordCount + uncommittedSecureItemCount + uncommittedPasskeyCount == 0
            }) {
                val importingContext = currentCoroutineContext()
                importingContext.ensureActive()
                try { withContext(NonCancellable) {
                    mdbx.upsertImportBatch(id, newPasswords, newSecureItems, newPasskeys) { objectIds ->
                        objectIds.forEach { objectId ->
                            passwordsByObject[objectId]?.let { committedPasswords += it.id }
                            secureItemsByObject[objectId]?.let { committedSecureItems += it.id }
                            passkeysByObject[objectId]?.let { committedPasskeys += it.id }
                        }
                        resumeStore.acknowledge(resumeId, committedPasswords, committedSecureItems, committedPasskeys)
                        progress.report(TransferProgress(TransferPhase.WRITING,
                            (committedPasswords.size + committedSecureItems.size + committedPasskeys.size).toLong(), total))
                        // Finish and acknowledge the in-flight native batch before honoring
                        // cancellation; never continue writing the rest of a large import.
                        importingContext.ensureActive()
                    }
                } } catch (rejected: MdbxImportRejectedException) {
                    // The native limit error proves atomic rollback, or planning rejected before entry.
                    // Every preceding successful batch was acknowledged; remaining rows are our drafts.
                    discardRejectedMdbxDrafts()
                    definitivelyRejected = true
                }
            }
            discardUncommitted()
            progress.report(TransferProgress(TransferPhase.ATTACHMENTS))
            val attachments = AttachmentContainer.facade(context)
            val attachmentDao = database.attachmentDao()
            touchedPasswordIds.filter { it !in passwordIds || it in committedPasswords }.chunked(500).forEach { ids ->
                attemptSupplement {
                    attachmentDao.parentsWithActiveAttachments(ids).forEach { entryId ->
                        attemptSupplement { attachments.mirrorAttachmentsForPassword(entryId) }
                    }
                }
            }
            touchedSecureItemIds.filter { it !in secureItemIds || it in committedSecureItems }.chunked(500).forEach { ids ->
                attemptSupplement {
                    attachmentDao.secureItemsWithActiveAttachments(ids).forEach { itemId ->
                        attemptSupplement { attachments.mirrorAttachmentsForOwner(AttachmentOwner.secureItem(itemId)) }
                    }
                }
            }
            attemptSupplement { mdbx.flushPendingWorkingCopy(id) }
            if (definitivelyRejected || (uncommittedPasswordCount + uncommittedSecureItemCount + uncommittedPasskeyCount == 0 && supplementalFailures == 0))
                resumeStore.complete(resumeId)
        }
        destination.bitwardenId?.let { id ->
            attemptSupplement {
                BitwardenImportAttachmentQueue(context).enqueue(id,
                    touchedPasswordIds.map(AttachmentOwner::password) + touchedSecureItemIds.map(AttachmentOwner::secureItem))
                BitwardenMutationSyncBridge.requestLocalMutationSync(context, id)
            }
        }
    }

    private suspend fun attemptBatch(block: suspend () -> Unit) {
        // Once a native write starts, record its acknowledgement even if the caller is cancelled.
        try { withContext(NonCancellable) { block() } }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { /* Count uncommitted rows after every batch has had a chance to finish. */ }
    }

    private suspend fun attemptSupplement(countFailure: () -> Boolean = { true }, block: suspend () -> Unit) {
        try { block() }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { if (countFailure()) supplementalFailures++ }
    }

    private suspend fun discardRejectedMdbxDrafts() {
        val attachments = AttachmentContainer.facade(context)
        (passkeyIds - committedPasskeys).forEach { database.passkeyDao().deleteByRecordId(it) }
        (secureItemIds - committedSecureItems).forEach { id ->
            attachments.list(AttachmentOwner.secureItem(id)).forEach { attachments.forgetLocalAttachment(it.id) }
            database.secureItemDao().deleteItemById(id)
        }
        (passwordIds - committedPasswords).forEach { id ->
            attachments.list(AttachmentOwner.password(id)).forEach { attachments.forgetLocalAttachment(it.id) }
            database.passwordEntryDao().deletePasswordEntryById(id)
        }
    }

    /** Native writes are atomic per batch. Remove only new projections whose batch did not commit. */
    suspend fun discardUncommitted() {
        // Native commit and publication can succeed even when acknowledgement fails.
        // Keep MDBX intent rows, protected keys and encrypted assets for recovery.
        if (destination.mdbxId != null || destination.keepassId == null) return
        (passkeyIds - committedPasskeys).forEach { passkeys.deletePasskeyByRecordId(it) }
        val attachments = AttachmentContainer.facade(context)
        (secureItemIds - committedSecureItems).forEach { id ->
            attachments.list(AttachmentOwner.secureItem(id)).forEach { attachments.forgetLocalAttachment(it.id) }
            secureItemWriter.deleteItemById(id)
        }
        (passwordIds - committedPasswords).forEach { id ->
            attachments.purgeByPassword(id)
            passwordWriter.deletePasswordEntryById(id)
        }
    }

    companion object {
        suspend fun resumePending(context: Context, databaseId: Long, progress: TransferProgressReporter = TransferProgressReporter.None) = withContext(Dispatchers.IO) {
            val authorize = mdbxAttachmentAuthorization()
            val db = PasswordDatabase.getDatabase(context)
            val security = SecurityManager(context)
            val source = MdbxOperationJournal.source(requireNotNull(db.localMdbxDatabaseDao().getDatabaseById(databaseId)))
            val mdbx = MdbxRepositoryFactory.create(context, db, security)
            val store = MdbxImportResumeStore(context)
            MdbxOperationJournal(context, security, "import-resume").withLock(databaseId) {
            for (intent in store.list(databaseId)) {
                currentCoroutineContext().ensureActive(); authorize()
                check(intent.source == source) { "The import destination changed; recovery materials were retained" }
                val writer = ImportDestinationWriter(context, ImportDestination(ImportDestinationKind.MDBX, databaseId),
                    PasswordRepository(db.passwordEntryDao(), mdbxRepository = mdbx),
                    SecureItemRepository(db.secureItemDao(), mdbxRepository = mdbx, decryptSensitiveValue = security::decryptDataIfMonicaCiphertext), progress)
                writer.resumeId = intent.id; writer.resumeSource = intent.source
                writer.passwordIds += intent.passwords; writer.secureItemIds += intent.items; writer.passkeyIds += intent.passkeys
                writer.committedPasswords += intent.committedPasswords; writer.committedSecureItems += intent.committedItems
                writer.committedPasskeys += intent.committedPasskeys
                writer.touchedPasswordIds += intent.touchedPasswords; writer.touchedSecureItemIds += intent.touchedItems
                check(intent.passwords.chunked(500).all { ids ->
                    val rows = db.passwordEntryDao().getPasswordsByIds(ids)
                    rows.size == ids.size && rows.all { it.mdbxDatabaseId == databaseId }
                } &&
                    intent.items.all { db.secureItemDao().getItemById(it)?.mdbxDatabaseId == databaseId } &&
                    intent.passkeys.all { db.passkeyDao().getPasskeyByRecordId(it)?.mdbxDatabaseId == databaseId }) {
                    "An import staging record is unavailable; recovery materials were retained"
                }
                val native = Mdbx2Repository(context, db.localMdbxDatabaseDao(), security)
                val committedObjects = native.completedImportObjects(databaseId)
                if (committedObjects.isNotEmpty()) {
                    val vaultId = native.withVaultForSync(databaseId) { _, vault -> vault.info().vaultId }
                    intent.rows.filter { mdbx2PhysicalEntryId(vaultId, it.objectId) in committedObjects }.forEach { row ->
                        when (row.kind) {
                            "password" -> writer.committedPasswords += row.id
                            "secure" -> writer.committedSecureItems += row.id
                            "passkey" -> writer.committedPasskeys += row.id
                        }
                    }
                }
                writer.finish()
                check(writer.uncommittedPasswordCount + writer.uncommittedSecureItemCount + writer.uncommittedPasskeyCount + writer.supplementalFailures == 0) {
                    "Import recovery is incomplete; original data and recovery materials were retained"
                }
            }
            authorize()
            }
        }

        suspend fun destinations(context: Context, forExport: Boolean = false): List<ImportDestinationOption> = withContext(Dispatchers.IO) {
            val db = PasswordDatabase.getDatabase(context)
            val kp = KeePassKdbxService(context, db.localKeePassDatabaseDao(), SecurityManager(context))
            val bw = BitwardenRepository.getInstance(context)
            buildList {
                add(ImportDestinationOption(ImportDestination.Local, "Monica", context.getString(R.string.database_source_local)))
                db.localKeePassDatabaseDao().getAllDatabasesSync().forEach { record ->
                    val writable = !kp.isDatabaseReadOnly(record.id)
                    add(ImportDestinationOption(ImportDestination(ImportDestinationKind.KEEPASS, record.id), record.name,
                        if (writable) "KeePass · KDBX" else context.getString(R.string.exchange_destination_readonly), writable || forExport))
                }
                db.localMdbxDatabaseDao().getAvailableDatabasesSnapshot().forEach { record ->
                    add(ImportDestinationOption(ImportDestination(ImportDestinationKind.MDBX, record.id), record.name, "MDBX"))
                }
                db.bitwardenVaultDao().getAllVaults().forEach { vault ->
                    val unlocked = vault.isConnected && bw.isVaultUnlocked(vault.id)
                    add(ImportDestinationOption(ImportDestination(ImportDestinationKind.BITWARDEN, vault.id),
                        BitwardenVaultLabels.label(context, vault),
                        if (unlocked) "Bitwarden · ${vault.serverUrl}" else context.getString(R.string.exchange_destination_unlock), unlocked))
                }
            }
        }
    }
}
