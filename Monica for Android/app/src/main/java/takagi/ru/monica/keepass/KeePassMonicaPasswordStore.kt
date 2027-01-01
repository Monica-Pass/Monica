package takagi.ru.monica.keepass

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.*
import takagi.ru.monica.repository.PasswordDetailSnapshot
import takagi.ru.monica.utils.KeePassMonicaWorkspaceRead
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import takagi.ru.monica.data.CustomField
import takagi.ru.monica.data.model.PasswordStackFields
import takagi.ru.monica.data.CustomFieldDraft
import takagi.ru.monica.data.model.PasswordTags
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.PasswordHistoryEntry
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.PasskeyEntry
import takagi.ru.monica.repository.Mdbx2NativeReadSessions
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.utils.KeePassKdbxService
import takagi.ru.monica.utils.KeePassGroupInfo
import takagi.ru.monica.utils.KeePassCustomFieldData
import takagi.ru.monica.utils.KeePassMonicaPasswordProjection
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.Date
import java.util.UUID
import takagi.ru.monica.attachments.model.Attachment
import takagi.ru.monica.attachments.model.AttachmentOwner
import takagi.ru.monica.attachments.executor.KeePassAttachmentRef

internal data class KeePassMonicaPasswordDraft(
    val uuid: UUID,
    val existing: Boolean,
    val parentGroupUuid: UUID,
    val fields: List<KeePassFieldChange>,
    val tags: List<String>? = null,
)

internal enum class KeePassFileState { READY, BUSY, SAVED, EXTERNAL_RELOADED, RELOADED, MERGED, MERGED_CONFLICTS, RELOAD_FAILED, WRITE_FAILED }

internal class KeePassFileNotice(val state: KeePassFileState)

/** An in-memory presentation adapter. Its IDs are never Room rows or KDBX ownership fields. */
internal class KeePassMonicaPasswordStore(
    private val service: KeePassKdbxService,
    private val security: SecurityManager? = null,
    private val prepareProjects: ((List<PasswordEntry>, String) -> Map<String, List<PasswordEntry>>?)? = null,
) {
    internal data class Snapshot(
        val browser: KeePassNativeBrowserSnapshot,
        val rows: List<PasswordEntry>,
        val customFields: Map<Long, List<CustomField>>,
        val secureItems: List<SecureItem>,
        val lockVersion: Long,
        val appGeneration: Long,
        val passkeys: List<PasskeyEntry>,
        val sourceBrowser: KeePassNativeBrowserSnapshot = browser,
        val passwordProjection: KeePassMonicaPasswordProjection? = null,
        val tagsById: Map<Long, List<String>>,
        private val parentGroupsById: Map<Long, KeePassNativeGroupIdentity>,
        val stackFields: PasswordStackFields = PasswordStackFields.from(customFields),
        val readGeneration: Long = SecurityManager.dataReadGeneration.value,
        val groups: List<KeePassGroupInfo> = emptyList(),
    ) {
        // UI cache keys identify this projection without keeping its decrypted rows alive.
        val presentationId = Any()
        val needsPhotoHydration = secureItems.any { it.itemType == ItemType.BANK_CARD || it.itemType == ItemType.DOCUMENT }
        val rowsById by lazy { rows.associateBy { it.id } }
        val rowsByUuid by lazy { rows.associateBy { it.keepassEntryUuid } }
        private val rootScope = KeePassPasswordNativeScope(browser.databaseId)
        private val rootRows by lazy { collectScopeRows(rootScope) }

        @Volatile
        private var otherScopeRows: Pair<KeePassPasswordNativeScope, List<PasswordEntry>>? = null

        fun cachedScopeRows(scope: KeePassPasswordNativeScope): List<PasswordEntry>? =
            if (scope == rootScope) rootRows else otherScopeRows?.takeIf { it.first == scope }?.second

        @Synchronized
        fun scopeRows(scope: KeePassPasswordNativeScope): List<PasswordEntry> {
            cachedScopeRows(scope)?.let { return it }
            return collectScopeRows(scope).also { otherScopeRows = scope to it }
        }

        private var rootProjects: Pair<String, Map<String, List<PasswordEntry>>>? = null
        @Volatile private var requestedMatchMode: String? = null

        // Only carry a work hint across revisions, never the old groups or their entries.
        fun requestRootProjects(entries: List<PasswordEntry>, matchMode: String?) {
            requestedMatchMode = matchMode?.takeIf { entries === rootRows }
        }

        fun projectsFor(entries: List<PasswordEntry>, matchMode: String): Map<String, List<PasswordEntry>>? =
            rootProjects?.takeIf { it.first == matchMode && entries === rootRows }?.second

        suspend fun prepareListRows(
            previous: Snapshot?,
            prepareProjects: ((List<PasswordEntry>, String) -> Map<String, List<PasswordEntry>>?)?,
        ) {
            scopeRows(rootScope)
            previous?.otherScopeRows?.first?.let(::scopeRows)
            // Keep the projection inside this exact revision, with the same lifetime as its rows.
            val mode = previous?.requestedMatchMode ?: return
            if (prepareProjects != null && rootRows.isNotEmpty()) {
                rootProjects = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    try {
                        prepareProjects(rootRows, mode)?.let { mode to it }
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        // Presentation work must not turn an already committed save into a failure.
                        null
                    }
                }
            }
        }

        private fun collectScopeRows(scope: KeePassPasswordNativeScope): List<PasswordEntry> {
            val group = scope.resolveGroup(browser)?.identity ?: return emptyList()
            val groups = browser.descendantGroupIdentities(group)
            return rows.filter { row ->
                val parent = parentGroupsById[row.id]
                !row.isArchived && !row.isDeleted && (!scope.starred || row.isFavorite) &&
                    parent in groups && (!scope.uncategorized || parent == browser.rootGroup.identity)
            }
        }
    }

    private val mutex = Mutex()
    // clear() revokes in-flight reads even if there is no published snapshot yet.
    // discardRevoked() only removes old generations and cannot cancel a fresh read.
    private val readTokens = mutableMapOf<Long, Any>()
    private val snapshots = MutableStateFlow<Map<Long, Snapshot>>(emptyMap())
    val presentationSnapshots = snapshots.asStateFlow()
    private data class ListGrant(val version: Long, val generation: Long)
    private val listAuthorizations = mutableMapOf<Long, ListGrant>()

    private fun Snapshot.isCurrent(): Boolean = SessionManager.isUnlocked.value &&
        appGeneration == SessionManager.lockGeneration.value && readGeneration == SecurityManager.dataReadGeneration.value &&
        lockVersion == (KeePassKdbxService.nativeLockVersions.value[browser.databaseId] ?: 0L)

    private fun currentSnapshot(databaseId: Long): Snapshot? =
        snapshots.value[databaseId]?.takeIf { it.isCurrent() }

    fun isPublished(snapshot: Snapshot): Boolean = currentSnapshot(snapshot.browser.databaseId) === snapshot

    // A list may resume a verified selection across editor/detail navigation. Only the
    // store owns the current snapshot, so a save also advances the resumed list.
    internal class ListSelection(val databaseId: Long) {
        val foreground = Mdbx2NativeReadSessions.foregroundSession.value
        val readGeneration = SecurityManager.dataReadGeneration.value
        val generation = SessionManager.lockGeneration.value
        val lockVersion = KeePassKdbxService.nativeLockVersions.value[databaseId] ?: 0L

        fun isCurrent() = SessionManager.isUnlocked.value && generation == SessionManager.lockGeneration.value &&
            foreground == Mdbx2NativeReadSessions.foregroundSession.value &&
            readGeneration == SecurityManager.dataReadGeneration.value &&
            lockVersion == (KeePassKdbxService.nativeLockVersions.value[databaseId] ?: 0L)
    }

    private var selection: ListSelection? = null
    private var listReady = false

    @Synchronized
    fun selectList(databaseId: Long?): ListSelection? {
        val previous = selection
        if (previous != null && previous.databaseId == databaseId && previous.isCurrent()) return previous
        listReady = false
        selection = databaseId?.let(::ListSelection)
        return selection
    }

    @Synchronized
    fun resumeList(databaseId: Long?, completed: ListSelection? = null): Snapshot? {
        val selected = selection ?: return null
        if (completed !== selected && (selected.foreground == null ||
                _fileStates.value[databaseId]?.state == KeePassFileState.RELOAD_FAILED)) return null
        if (!listReady || selected.databaseId != databaseId ||
            !selected.isCurrent() || !isDatabaseAvailable(selected.databaseId)) return null
        return currentSnapshot(selected.databaseId)?.takeIf {
            service.isPublishedRevision(selected.databaseId, it.browser.sourceRevision)
        }
    }

    @Synchronized
    fun finishListRead(request: ListSelection, success: Boolean): Boolean {
        if (selection !== request || !request.isCurrent()) return false
        listReady = success && currentSnapshot(request.databaseId) != null && !isListAuthenticationRequired(request.databaseId)
        return listReady
    }

    // Explicit lock epochs, never decoded-LRU membership, decide whether list access needs authentication.
    fun isListAuthenticationRequired(databaseId: Long): Boolean = synchronized(this) {
        val version = KeePassKdbxService.nativeLockVersions.value[databaseId] ?: 0L
        version > 0L && listAuthorizations[databaseId] != ListGrant(version, SessionManager.lockGeneration.value)
    }

    fun authorizeListRead(databaseId: Long, expectedVersion: Long, expectedGeneration: Long) = synchronized(this) {
        check(SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == expectedGeneration)
        check((KeePassKdbxService.nativeLockVersions.value[databaseId] ?: 0L) == expectedVersion)
        listAuthorizations[databaseId] = ListGrant(expectedVersion, expectedGeneration)
    }
    private val _fileStates = MutableStateFlow<Map<Long, KeePassFileNotice>>(emptyMap())
    val fileStates = _fileStates.asStateFlow()
    private val lastSourceChecks = mutableMapOf<Long, Long>()
    private fun fileState(id: Long, state: KeePassFileState) { _fileStates.update { it + (id to KeePassFileNotice(state)) } }
    fun dismissFileNotice(id: Long, notice: KeePassFileNotice) {
        _fileStates.update { if (it[id] === notice) it + (id to KeePassFileNotice(KeePassFileState.READY)) else it }
    }
    private val active = MutableStateFlow<Set<Long>>(emptySet())
    private val identities = mutableMapOf<Long, KeePassNativeEntryIdentity>()
    private val drafts = mutableMapOf<Long, Snapshot>()
    // Keep only IDs after a lock. A stale editor must not silently adopt a reopened list's revision.
    private val revokedDraftIds = mutableSetOf<Long>()

    private fun MutableMap<Long, Snapshot>.editorDraft(id: Long): Snapshot? = synchronized(this@KeePassMonicaPasswordStore) {
        check(id !in revokedDraftIds) { "KeePass draft was locked" }
        get(id)
    }

    private fun MutableMap<Long, Snapshot>.beginEdit(id: Long, snapshot: Snapshot) {
        revokedDraftIds.remove(id)
        this[id] = snapshot
    }
    private val secureIdentities = mutableMapOf<Long, KeePassNativeEntryIdentity>()
    private val secureDrafts = mutableMapOf<Long, Snapshot>()
    private val passkeyIdentities = mutableMapOf<Long, KeePassNativeEntryIdentity>()
    private val passkeyDrafts = mutableMapOf<Long, Snapshot>()
    private data class HistoryIdentity(val entry: KeePassNativeEntryIdentity, val index: Int, val revision: String)
    private val historyIdentities = mutableMapOf<Long, HistoryIdentity>()
    val attachmentRows: Flow<Map<AttachmentOwner, List<Attachment>>> = combine(snapshots, SessionManager.isUnlocked,
        KeePassKdbxService.nativeLockVersions, SessionManager.lockGeneration) { data, unlocked, _, _ ->
        if (!unlocked) emptyMap() else buildMap {
            data.values.filter { it.isCurrent() }.forEach { snapshot ->
                val owners = snapshot.rows.map { AttachmentOwner.password(it.id) to it.keepassEntryUuid } +
                    snapshot.secureItems.map { AttachmentOwner.secureItem(it.id) to it.keepassEntryUuid }
                owners.forEach { (owner, uuid) ->
                    val record = snapshot.browser.entriesByIdentity[KeePassNativeEntryIdentity(snapshot.browser.databaseId, UUID.fromString(uuid))]?.singleOrNull()
                    put(owner, record?.attachments.orEmpty().map { asset ->
                        val ref = KeePassAttachmentRef.from(asset.hash, asset.name).encode()
                        Attachment(id = attachmentId(owner, ref), parentPasswordId = owner.passwordId,
                            parentSecureItemId = owner.secureItemId, source = "KEEPASS", fileName = asset.name,
                            mimeType = java.net.URLConnection.guessContentTypeFromName(asset.name) ?: "application/octet-stream",
                            sizeBytes = (asset.binary?.rawContent?.size ?: 0).toLong(), keepassBinaryRef = ref, downloadState = "PENDING",
                            createdAt = 0L, updatedAt = 0L)
                    }.distinctBy { it.id })
                }
            }
        }
    }

    fun attachmentId(owner: AttachmentOwner, ref: String): Long = synchronized(this) {
        val identity = if (owner.kind == AttachmentOwner.Kind.PASSWORD) identities[owner.id] else secureIdentities[owner.id]
        auxiliaryId(requireNotNull(identity), "attachment:${owner.kind}:$ref")
    }

    suspend fun addAttachment(owner: AttachmentOwner, fileName: String, bytes: ByteArray) = mutateAttachments(owner) { identity, revision ->
        service.addNativeAttachment(identity.databaseId, identity.entryUuid, fileName, bytes, revision).getOrThrow()
    }

    suspend fun removeAttachment(owner: AttachmentOwner, ref: String) = mutateAttachments(owner) { identity, revision ->
        val asset = requireNotNull(currentSnapshot(identity.databaseId)).browser.entriesByIdentity[identity]!!.single().attachments
            .first { KeePassAttachmentRef.from(it.hash, it.name).encode() == ref }
        service.deleteNativeAttachment(identity.databaseId, identity.entryUuid, asset.hash, asset.name, revision).getOrThrow()
    }

    private suspend fun <T> mutateAttachments(owner: AttachmentOwner, mutation: suspend (KeePassNativeEntryIdentity, String) -> T): T = mutex.withLock {
        val identity = synchronized(this) { requireNotNull(if (owner.kind == AttachmentOwner.Kind.PASSWORD) identities[owner.id] else secureIdentities[owner.id]) }
        requireReadable(identity.databaseId)
        val before = requireNotNull(currentSnapshot(identity.databaseId))
        val draft = if (owner.kind == AttachmentOwner.Kind.PASSWORD) drafts.editorDraft(owner.id) else secureDrafts.editorDraft(owner.id)
        check(draft == null || (draft.isCurrent() && draft.browser.sourceRevision == before.browser.sourceRevision)) { "KeePass draft is stale; reload before changing attachments" }
        val result = mutation(identity, before.browser.sourceRevision.sha256)
        val after = load(identity.databaseId)
        // Only our own revision-checked attachment mutation may advance an existing form's baseline.
        synchronized(this) {
            listOf(drafts, secureDrafts, passkeyDrafts).forEach { map ->
                map.entries.filter { it.value.browser.databaseId == identity.databaseId && it.value.browser.sourceRevision == before.browser.sourceRevision }
                    .forEach { it.setValue(after) }
            }
        }
        result
    }
    private fun <T> activeItems(select: (Snapshot) -> List<T>): Flow<Map<Long, List<T>>> =
        combine(snapshots, active, SessionManager.isUnlocked, KeePassKdbxService.nativeLockVersions,
            SessionManager.lockGeneration) { data, ids, _, _, _ ->
            ids.associateWith { id -> data[id]?.takeIf { it.isCurrent() }?.let(select).orEmpty() }
        }

    val activeRows = activeItems { it.rows }
    val activeSecureRows = activeItems { it.secureItems }
    val activePasskeys = activeItems { it.passkeys }
    fun isActive(databaseId: Long): Boolean = databaseId in active.value
    fun isDatabaseAvailable(databaseId: Long): Boolean = SessionManager.isUnlocked.value &&
        !isListAuthenticationRequired(databaseId) && service.isDatabaseUnlocked(databaseId)
    fun canWriteDatabase(databaseId: Long): Boolean = isDatabaseAvailable(databaseId) && !service.isDatabaseReadOnly(databaseId)
    fun activate(databaseId: Long, enabled: Boolean) {
        active.update { if (enabled) it + databaseId else it - databaseId }
    }

    // A delayed lock notification must not discard a fresh read or a new explicit grant.
    @Synchronized
    fun discardRevoked() {
        historyIdentities.entries.removeAll { currentSnapshot(it.value.entry.databaseId) == null }
        listAuthorizations.entries.removeAll { (id, grant) ->
            !SessionManager.isUnlocked.value || grant.generation != SessionManager.lockGeneration.value ||
                grant.version != KeePassKdbxService.nativeLockVersions.value[id]
        }
        val revoked = snapshots.value.filterValues { !it.isCurrent() }.keys
        snapshots.update { it - revoked }
        _fileStates.update { it - revoked }
        listOf(drafts, secureDrafts, passkeyDrafts).forEach { map ->
            map.entries.removeAll { (id, snapshot) ->
                val revokedDraft = !snapshot.isCurrent()
                if (revokedDraft) revokedDraftIds.add(id)
                revokedDraft
            }
        }
    }

    @Synchronized
    fun clear(databaseId: Long) {
        readTokens.remove(databaseId)
        if (selection?.databaseId == databaseId) selectList(null)
        listAuthorizations.remove(databaseId)
        historyIdentities.entries.removeAll { it.value.entry.databaseId == databaseId }
        snapshots.update { it - databaseId }
        _fileStates.update { it - databaseId }
        listOf(drafts, secureDrafts, passkeyDrafts).forEach { map ->
            map.entries.removeAll { it.value.browser.databaseId == databaseId }
        }
    }

    private fun requireReadable(databaseId: Long) {
        check(SessionManager.isUnlocked.value) { "Monica is locked" }
        check(!isListAuthenticationRequired(databaseId)) { "KeePass database is locked" }
    }

    suspend fun refresh(databaseId: Long): Snapshot = mutex.withLock { load(databaseId) }

    /** Only the visible list polls. Draft baselines remain unchanged so stale editors cannot overwrite it. */
    suspend fun checkForExternalChanges(databaseId: Long): Boolean = mutex.withLock {
        val before = snapshots.value[databaseId] ?: return@withLock false
        if (!before.isCurrent() || !service.isDatabaseUnlocked(databaseId)) return@withLock false
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - (lastSourceChecks[databaseId] ?: 0L) < 1500L) return@withLock false
        lastSourceChecks[databaseId] = now
        try {
            if (service.currentNativeSourceRevision(databaseId) == before.browser.sourceRevision) {
                if (_fileStates.value[databaseId]?.state == KeePassFileState.RELOAD_FAILED) fileState(databaseId, KeePassFileState.RELOADED)
                return@withLock false
            }
            service.reloadNativeDatabase(databaseId)
            load(databaseId)
            fileState(databaseId, KeePassFileState.EXTERNAL_RELOADED)
            true
        } catch (error: Exception) {
            if (error is kotlinx.coroutines.CancellationException) throw error
            fileState(databaseId, KeePassFileState.RELOAD_FAILED)
            false
        }
    }

    suspend fun reload(databaseId: Long, refreshRemoteSource: (suspend () -> Unit)? = null): Snapshot = mutex.withLock {
        requireReadable(databaseId)
        fileState(databaseId, KeePassFileState.BUSY)
        try {
            val previousRevision = snapshots.value[databaseId]?.browser?.sourceRevision
            if (refreshRemoteSource == null) service.reloadNativeDatabase(databaseId) else refreshRemoteSource()
            load(databaseId).also { fileState(databaseId,
                if (previousRevision != null && previousRevision != it.browser.sourceRevision) KeePassFileState.EXTERNAL_RELOADED else KeePassFileState.RELOADED) }
        } catch (error: Exception) {
            fileState(databaseId, KeePassFileState.RELOAD_FAILED)
            throw error
        }
    }

    suspend fun saveDatabase(databaseId: Long) = mutex.withLock {
        requireReadable(databaseId)
        val before = currentSnapshot(databaseId) ?: load(databaseId)
        fileState(databaseId, KeePassFileState.BUSY)
        try {
            service.saveNativeDatabase(databaseId, before.browser.sourceRevision.sha256)
            load(databaseId)
            fileState(databaseId, KeePassFileState.SAVED)
        } catch (error: Exception) {
            fileState(databaseId, KeePassFileState.WRITE_FAILED)
            throw error
        }
    }

    suspend fun mergeCurrentDatabase(databaseId: Long) = mutex.withLock {
        requireReadable(databaseId)
        val before = currentSnapshot(databaseId) ?: load(databaseId)
        fileState(databaseId, KeePassFileState.BUSY)
        try {
            val conflicts = service.synchronizeCurrentNativeDatabase(databaseId, before.browser.sourceRevision.sha256)
            load(databaseId)
            fileState(databaseId, if (conflicts > 0) KeePassFileState.MERGED_CONFLICTS else KeePassFileState.MERGED)
        } catch (error: Exception) {
            fileState(databaseId, KeePassFileState.WRITE_FAILED)
            throw error
        }
    }

    suspend fun mergeDatabase(databaseId: Long, source: android.net.Uri, password: String, keyFile: android.net.Uri?) = mutex.withLock {
        requireReadable(databaseId)
        val before = currentSnapshot(databaseId) ?: load(databaseId)
        fileState(databaseId, KeePassFileState.BUSY)
        try {
            val conflicts = service.synchronizeNativeDatabaseFrom(databaseId, source, password, keyFile, before.browser.sourceRevision.sha256)
            load(databaseId)
            fileState(databaseId, if (conflicts > 0) KeePassFileState.MERGED_CONFLICTS else KeePassFileState.MERGED)
        } catch (error: Exception) {
            fileState(databaseId, KeePassFileState.WRITE_FAILED)
            throw error
        }
    }

    private suspend fun load(databaseId: Long): Snapshot = readAndPublish(databaseId) { previous ->
        // A cache eviction can remove the encrypted photo even when the file is unchanged.
        val reusable = previous?.takeUnless { it.needsPhotoHydration }
        service.loadMonicaWorkspace(databaseId, reusable?.sourceBrowser, previous?.passwordProjection).getOrThrow()
    }

    private suspend fun commitPasswords(
        databaseId: Long,
        prepared: List<KeePassMonicaPasswordDraft>,
        removed: Set<UUID>,
        revision: String,
    ): Snapshot = readAndPublish(databaseId) { previous ->
        service.saveMonicaPasswordDrafts(databaseId, prepared, removed, revision, previous?.passwordProjection).getOrThrow()
    }

    /** Callers serialize reads and commits with the store mutex. Both publish one coherent revision. */
    private suspend fun readAndPublish(
        databaseId: Long,
        readRevision: suspend (Snapshot?) -> KeePassMonicaWorkspaceRead,
    ): Snapshot {
        val token = synchronized(this) { readTokens.getOrPut(databaseId) { Any() } }
        val generation = SessionManager.lockGeneration.value
        val readGeneration = SecurityManager.dataReadGeneration.value
        val lockVersion = KeePassKdbxService.nativeLockVersions.value[databaseId] ?: 0L
        requireReadable(databaseId)
        val previous = currentSnapshot(databaseId)
        val read = readRevision(previous)
        currentCoroutineContext().ensureActive()
        check(read.sourceBrowser.databaseId == databaseId)
        val snapshot = if (read.workspace == null) {
            checkNotNull(previous).also { check(it.sourceBrowser === read.sourceBrowser) }
        } else {
            requireReadable(databaseId)
            buildSnapshot(read, previous, generation, readGeneration, lockVersion)
        }
        currentCoroutineContext().ensureActive()
        return SessionManager.publishAtGeneration(generation) {
            synchronized(this) {
                requireReadable(databaseId)
                check(readTokens[databaseId] === token) { "KeePass snapshot invalidated" }
                check(snapshot.isCurrent()) { "KeePass database was locked while reading" }
                check(service.isPublishedRevision(databaseId, snapshot.browser.sourceRevision)) {
                    "KeePass revision superseded"
                }
                if (snapshot !== previous) {
                    snapshots.update { it + (databaseId to snapshot) }
                    _fileStates.update { if (databaseId in it) it else it + (databaseId to KeePassFileNotice(KeePassFileState.READY)) }
                }
                snapshot
            }
        } ?: error("Monica locked while reading KeePass database")
    }

    private suspend fun buildSnapshot(
        read: KeePassMonicaWorkspaceRead,
        previous: Snapshot?,
        generation: Long,
        readGeneration: Long,
        lockVersion: Long,
    ): Snapshot {
        val workspace = requireNotNull(read.workspace)
        val databaseId = read.sourceBrowser.databaseId
        check(workspace.sessionRevision == read.sourceBrowser.sourceRevision.sha256) { "KeePass database changed while reading" }
        val browser = read.sourceBrowser.copy(passwordEntryUuids = workspace.passwords.asSequence()
            .filterNot { it.isInRecycleBin }.map { UUID.fromString(it.entryUuid) }.toHashSet())
        val tagsById = mutableMapOf<Long, List<String>>()
        val custom = linkedMapOf<Long, List<CustomField>>()
        val parentGroupsById = mutableMapOf<Long, KeePassNativeGroupIdentity>()
        // The service retains the exact source object only for unchanged entries, with
        // the same group and no REF dependencies. Resolve cross-row links afresh below.
        val priorSources = previous?.passwordProjection?.byUuid.orEmpty()
        val priorRows = previous?.rowsByUuid.orEmpty()
        val rows = workspace.passwords.filterNot { it.isInRecycleBin }.map { source ->
            val uuid = UUID.fromString(requireNotNull(source.entryUuid))
            val identity = KeePassNativeEntryIdentity(databaseId, uuid)
            val record = browser.entriesByIdentity[identity]?.singleOrNull()
                ?: error("KeePass entry identity is missing or ambiguous")
            val unchanged = priorRows[source.entryUuid]?.takeIf {
                priorSources[source.entryUuid] === source && synchronized(this) { identities[it.id] == identity }
            }
            val id = unchanged?.id ?: idFor(identity)
            if (!record.isInRecycleBin) parentGroupsById[id] = record.parentGroup
            if (record.tags.isNotEmpty()) tagsById[id] = record.tags
            if (unchanged != null && unchanged.ssoRefEntryId == null &&
                record.field("MonicaSsoRefEntryUuid")?.displayValue.isNullOrBlank() &&
                record.field("MonicaBoundNoteUuid")?.displayValue.isNullOrBlank()
            ) {
                custom[id] = requireNotNull(previous).customFields.getValue(id)
                return@map unchanged
            }
            val fields = source.presentationFields(id) { slot -> auxiliaryId(identity, slot) }
            custom[id] = previous?.customFields?.get(id)?.takeIf { it == fields } ?: fields
            source.presentationRow(id, databaseId, record)
        }
        val secureRows = workspace.secureItems.filterNot { it.isInRecycleBin }.map { source ->
            val identity = KeePassNativeEntryIdentity(databaseId, UUID.fromString(source.item.keepassEntryUuid))
            val record = browser.entriesByIdentity[identity]?.singleOrNull()
                ?: error("KeePass secure item identity is missing or ambiguous")
            val id = auxiliaryId(identity, "secure:${source.item.itemType}")
            if (record.tags.isNotEmpty()) tagsById[id] = record.tags
            synchronized(this) { secureIdentities[id] = identity }
            source.item.copy(id = id, itemData = if (source.item.itemType == ItemType.NOTE)
                security?.encryptData(source.item.itemData) ?: source.item.itemData else source.item.itemData)
        }
        val passkeys = workspace.passkeys.map { (uuid, row) ->
            val identity = KeePassNativeEntryIdentity(databaseId, uuid)
            val record = browser.entriesByIdentity[identity]?.singleOrNull()
                ?: error("KeePass passkey identity is missing or ambiguous")
            val id = auxiliaryId(identity, "passkey")
            if (record.tags.isNotEmpty()) tagsById[id] = record.tags
            synchronized(this) { passkeyIdentities[id] = identity }
            row.copy(id = id)
        }
        val presentedRows = resolveKeePassRowLinks(browser, workspace.passwords, rows, secureRows, previous?.rowsById.orEmpty())
        return Snapshot(browser, presentedRows, custom, secureRows, lockVersion, generation, passkeys,
            read.sourceBrowser, read.passwordProjection, tagsById, parentGroupsById, readGeneration = readGeneration,
            groups = workspace.groups,
        ).also { snapshot ->
            snapshot.prepareListRows(previous, prepareProjects)
        }
    }

    fun rows(databaseId: Long): Flow<List<PasswordEntry>> = flow {
        if (snapshots.value[databaseId]?.isCurrent() != true && SessionManager.isUnlocked.value) {
            try { refresh(databaseId) }
            catch (error: Exception) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                // A startup lock or failed initial read must not end this subscription.
                // The visible screen's explicit refresh can publish a valid snapshot later.
            }
        }
        emitAll(combine(snapshots, SessionManager.isUnlocked, KeePassKdbxService.nativeLockVersions,
            SessionManager.lockGeneration) { data, unlocked, _, _ ->
            if (unlocked && data[databaseId]?.isCurrent() == true) data[databaseId]?.rows.orEmpty() else emptyList()
        })
    }

    fun get(id: Long, forEdit: Boolean = false): PasswordEntry? = synchronized(this) {
        val identity = identities[id] ?: return null
        val snapshot = snapshots.value[identity.databaseId] ?: return null
        if (!snapshot.isCurrent()) return null
        snapshot.rowsById[id]?.also { if (forEdit) drafts.beginEdit(id, snapshot) }
    }

    /** Read both halves under one lock. The validator captures only the revision identity. */
    fun detail(id: Long): PasswordDetailSnapshot? = synchronized(this) {
        val databaseId = identities[id]?.databaseId ?: return null
        val snapshot = currentSnapshot(databaseId) ?: return null
        val row = snapshot.rowsById[id] ?: return null
        val revision = snapshot.presentationId
        val sourceRevision = snapshot.browser.sourceRevision
        if (!service.isPublishedRevision(databaseId, sourceRevision)) return null
        PasswordDetailSnapshot(row, snapshot.customFields[id].orEmpty(), requireCurrent = {
            check(currentSnapshot(databaseId)?.presentationId === revision &&
                service.isPublishedRevision(databaseId, sourceRevision)) { "KeePass detail is out of date" }
        })
    }

    /** All credentials loaded by one editor share the primary entry's opening revision. */
    fun prepareEditorSiblings(primaryId: Long, entryIds: List<Long>): Boolean = synchronized(this) {
        val origin = drafts[primaryId] ?: return false
        val databaseId = identities[primaryId]?.databaseId ?: return false
        val current = snapshots.value[databaseId] ?: return false
        if (!origin.isCurrent() || !current.isCurrent() ||
            origin.browser.sourceRevision != current.browser.sourceRevision || entryIds.any { id ->
                identities[id]?.databaseId != databaseId || id !in origin.rowsById
            }) return false
        entryIds.forEach { drafts.beginEdit(it, origin) }
        true
    }

    fun databaseId(id: Long): Long? = synchronized(this) { identities[id]?.databaseId }

    fun hasOriginalHistory(id: Long): Boolean = synchronized(this) {
        check(get(id) != null) { "KeePass entry is unavailable" }
        val identity = requireNotNull(identities[id])
        currentSnapshot(identity.databaseId)?.browser?.entriesByIdentity?.get(identity)?.singleOrNull()?.history?.isNotEmpty() == true
    }

    fun getSecure(id: Long, forEdit: Boolean = false): SecureItem? = synchronized(this) {
        val identity = secureIdentities[id] ?: return null
        val snapshot = snapshots.value[identity.databaseId] ?: return null
        if (!snapshot.isCurrent()) return null
        snapshot.secureItems.firstOrNull { it.id == id }?.also {
            if (forEdit && secureDrafts[id]?.isCurrent() != true) secureDrafts.beginEdit(id, snapshot)
        }
    }
    fun secureFlow(id: Long): Flow<SecureItem?> = combine(snapshots, SessionManager.isUnlocked) { _, _ -> getSecure(id) }
    // Read-only provenance for vault rows. Never persist a synthetic password binding.
    fun passkeyEntryUuid(row: PasskeyEntry): String? = synchronized(this) {
        val identity = passkeyIdentities[row.id] ?: return null
        if (identity.databaseId != row.keepassDatabaseId || !SessionManager.isUnlocked.value) return null
        val snapshot = snapshots.value[identity.databaseId] ?: return null
        if (!snapshot.isCurrent()) return null
        identity.entryUuid.toString()
    }

    fun getPasskey(id: Long, forEdit: Boolean = false): PasskeyEntry? = synchronized(this) {
        val identity = passkeyIdentities[id] ?: return null
        val snapshot = snapshots.value[identity.databaseId] ?: return null
        if (!snapshot.isCurrent()) return null
        snapshot.passkeys.firstOrNull { it.id == id }?.also {
            if (forEdit && passkeyDrafts[id]?.isCurrent() != true) passkeyDrafts.beginEdit(id, snapshot)
        }
    }
    suspend fun savePasskey(row: PasskeyEntry) = mutex.withLock {
        val identity = requireNotNull(synchronized(this) { passkeyIdentities[row.id] })
        requireReadable(identity.databaseId)
        check(row.keepassDatabaseId == identity.databaseId && row.mdbxDatabaseId == null && row.bitwardenVaultId == null) { "KeePass passkey ownership changed" }
        val origin = passkeyDrafts.editorDraft(row.id) ?: requireNotNull(currentSnapshot(identity.databaseId))
        check(origin.isCurrent()) { "KeePass passkey draft was locked" }
        service.saveMonicaPasskey(identity.databaseId, identity.entryUuid, row, origin.browser.sourceRevision.sha256).getOrThrow()
        load(identity.databaseId)
        synchronized(this) { passkeyDrafts.remove(row.id) }
    }
    suspend fun deletePasskey(row: PasskeyEntry) = mutex.withLock {
        val identity = requireNotNull(synchronized(this) { passkeyIdentities[row.id] })
        requireReadable(identity.databaseId)
        check(row.keepassDatabaseId == identity.databaseId) { "KeePass passkey ownership changed" }
        val snapshot = requireNotNull(currentSnapshot(identity.databaseId))
        check(snapshot.isCurrent() && snapshot.passkeys.singleOrNull { it.id == row.id } == row)
        service.removeMonicaPasskey(identity.databaseId, identity.entryUuid, row,
            snapshot.browser.sourceRevision.sha256).getOrThrow()
        load(identity.databaseId)
    }
    suspend fun saveSecure(item: SecureItem): SecureItem = mutex.withLock {
        val databaseId = requireNotNull(item.keepassDatabaseId)
        requireReadable(databaseId)
        val snapshot = currentSnapshot(databaseId) ?: load(databaseId)
        val origin = secureDrafts.editorDraft(item.id) ?: snapshot
        check(origin.isCurrent()) { "KeePass secure item draft was locked" }
        val identity = synchronized(this) { secureIdentities[item.id] }
        check(item.id == 0L || identity?.databaseId == databaseId) { "KeePass secure item ownership changed" }
        val record = identity?.let { origin.browser.entriesByIdentity[it]?.singleOrNull() }
        check(item.id == 0L || record != null) { "KeePass secure item no longer exists" }
        check(item.mdbxDatabaseId == null && item.bitwardenVaultId == null) { "KeePass ownership changed" }
        val uuid = identity?.entryUuid ?: UUID.randomUUID()
        service.saveMonicaSecureItem(databaseId, uuid, record != null, item,
            origin.browser.sourceRevision.sha256).getOrThrow()
        val after = load(databaseId)
        val saved = requireNotNull(after.secureItems.singleOrNull { it.keepassEntryUuid == uuid.toString() && it.itemType == item.itemType })
        synchronized(this) { secureDrafts.remove(saved.id) }
        saved
    }
    suspend fun deleteSecure(item: SecureItem, recycle: Boolean) = mutex.withLock {
        val databaseId = requireNotNull(item.keepassDatabaseId)
        requireReadable(databaseId)
        val identity = requireNotNull(synchronized(this) { secureIdentities[item.id] })
        check(identity.databaseId == databaseId && identity.entryUuid.toString() == item.keepassEntryUuid) { "KeePass selection identity changed" }
        val snapshot = currentSnapshot(databaseId) ?: error("KeePass database must be reloaded")
        if (snapshot.secureItems.none { it.id == item.id }) return@withLock
        service.deleteNativeEntries(databaseId, setOf(identity.entryUuid),
            if (recycle) KeePassNativeDeleteMode.RECYCLE_BIN else KeePassNativeDeleteMode.PERMANENT,
            snapshot.browser.sourceRevision.sha256).getOrThrow()
        load(databaseId)
    }

    fun filterScope(rows: List<PasswordEntry>, scope: KeePassPasswordNativeScope): List<PasswordEntry> {
        if (rows.isEmpty()) return emptyList()
        val snapshot = currentSnapshot(scope.databaseId) ?: return emptyList()
        // A refresh can reuse an entry ID while changing its fields or moving it to another group.
        if (rows != snapshot.rows) return emptyList()
        val matches = snapshot.scopeRows(scope)
        return if (isPublished(snapshot)) matches else emptyList()
    }

    fun cachedScopeRows(snapshot: Snapshot, scope: KeePassPasswordNativeScope): List<PasswordEntry>? =
        snapshot.cachedScopeRows(scope)?.takeIf { isPublished(snapshot) }

    /** The portable passkey row has only a path; its native entry carries the actual parent UUID. */
    fun passkeysInGroup(snapshot: Snapshot, group: KeePassNativeGroupIdentity): List<PasskeyEntry> = synchronized(this) {
        snapshot.passkeys.filter { row ->
            passkeyIdentities[row.id]?.let { snapshot.browser.entriesByIdentity[it]?.singleOrNull()?.parentGroup } == group
        }
    }

    fun tags(id: Long): List<String> = synchronized(this) {
        if (!SessionManager.isUnlocked.value) return emptyList()
        val identity = identities[id] ?: secureIdentities[id] ?: passkeyIdentities[id] ?: return emptyList()
        val snapshot = snapshots.value[identity.databaseId] ?: return emptyList()
        if (!snapshot.isCurrent()) return emptyList()
        snapshot.tagsById[id].orEmpty()
    }

    fun fields(id: Long): List<CustomField> = synchronized(this) {
        if (get(id) == null) emptyList() else snapshots.value[identities[id]?.databaseId]?.customFields?.get(id).orEmpty()
    }

    /** Batch search uses existing snapshot fields without opening files or scanning every row per id. */
    fun accountRemarks(ids: List<Long>): Map<Long, String> = synchronized(this) {
        if (!SessionManager.isUnlocked.value) return emptyMap()
        buildMap {
            for (id in ids) {
                val database = identities[id]?.databaseId ?: continue
                val snapshot = snapshots.value[database] ?: continue
                if (!snapshot.isCurrent()) continue
                val fields = snapshot.customFields[id] ?: continue
                takagi.ru.monica.data.model.ProjectCredentialGroup.searchRemark(fields)?.let { put(id, it) }
            }
        }
    }

    fun fieldsFlow(id: Long): Flow<List<CustomField>> = combine(snapshots, SessionManager.isUnlocked) { _, _ -> fields(id) }

    fun history(id: Long): Flow<List<PasswordHistoryEntry>> = combine(snapshots, SessionManager.isUnlocked) { data, unlocked ->
        val identity = synchronized(this) { identities[id] }
        if (!unlocked || identity == null || get(id) == null) emptyList() else {
            data[identity.databaseId]?.takeIf { it.isCurrent() }?.browser?.entriesByIdentity?.get(identity)?.singleOrNull()?.history.orEmpty()
                .sortedWith(compareByDescending<KeePassNativeHistoryVersion> { KeePassTransferredHistory.millis(it.nativeEntry) }
                    .thenByDescending { it.index })
                .map { version ->
                    val historyId = auxiliaryId(identity, "history:${version.index}:${version.times?.lastModificationTime}")
                    synchronized(this) { historyIdentities[historyId] = HistoryIdentity(identity, version.index,
                        requireNotNull(data[identity.databaseId]).browser.sourceRevision.sha256) }
                    PasswordHistoryEntry(
                    id = historyId, entryId = id,
                    password = version.fields.firstOrNull { it.name == "Password" }?.displayValue.orEmpty(),
                    lastUsedAt = Date(KeePassTransferredHistory.millis(version.nativeEntry) ?: 0L),
                ) }.filter { it.password.isNotEmpty() }
        }
    }

    /** Selection metadata uses the current list snapshot, independently of open editor drafts. */
    suspend fun applyManualStackMode(entryIds: List<Long>, groupId: String?, neverStack: Boolean): Int = mutex.withLock {
        require(groupId == null || !neverStack)
        groupId?.let { require(UUID.fromString(it).toString() == it) }
        val ids = entryIds.distinct()
        val selected = synchronized(this) { ids.map { id ->
            val identity = requireNotNull(identities[id]) { "Stale KeePass selection" }
            requireReadable(identity.databaseId)
            val snapshot = requireNotNull(currentSnapshot(identity.databaseId)) { "KeePass database must be reloaded" }
            check(snapshot.isCurrent()) { "KeePass selection was locked" }
            check(id in snapshot.rowsById) { "KeePass selected password no longer exists" }
            val record = requireNotNull(snapshot.browser.entriesByIdentity[identity]?.singleOrNull())
            check(!record.isInRecycleBin) { "KeePass selected password was deleted" }
            Triple(identity, snapshot, record)
        } }
        selected.groupBy { it.first.databaseId }.forEach { (databaseId, records) ->
            val snapshot = records.first().second
            val prepared = records.map { (_, _, record) ->
                val updated = record.fields.filterNot {
                    it.name == "__monica_manual_stack_group" || it.name == "__monica_no_stack"
                }.map { KeePassFieldChange(it.name, it.rawValue, it.isProtected) }.toMutableList()
                if (groupId != null) updated += KeePassFieldChange("__monica_manual_stack_group", groupId)
                if (neverStack) updated += KeePassFieldChange("__monica_no_stack", "1")
                KeePassMonicaPasswordDraft(record.identity.entryUuid, true, record.parentGroup.groupUuid, updated)
            }
            // Preserve revision checks, recovery copies and atomic replacement of this file.
            // Do not publish an editor draft here: a stale open editor must remain stale.
            commitPasswords(databaseId, prepared, emptySet(), snapshot.browser.sourceRevision.sha256)
        }
        ids.size
    }

    suspend fun save(databaseId: Long, entries: List<PasswordEntry>, fields: Map<Long, List<CustomFieldDraft>>,
                     removedIds: List<Long> = emptyList()): List<PasswordEntry> = mutex.withLock {
        saveLocked(databaseId, entries, fields, removedIds)
    }

    suspend fun saveCredentialRows(databaseId: Long, rows: List<Pair<PasswordEntry, List<CustomFieldDraft>>>): List<PasswordEntry> = mutex.withLock {
        saveLocked(databaseId, rows.map { it.first }, emptyMap(), emptyList(), rows.map { it.second })
    }

    /** Finish an already saved destination after sibling credentials and assets were written. */
    suspend fun publishEmbeddedContent(entryId: Long, commit: takagi.ru.monica.data.model.DeferredEmbeddedContentSave.Commit) = mutex.withLock {
        val identity = synchronized(this) { requireNotNull(identities[entryId]) }
        requireReadable(identity.databaseId)
        val current = requireNotNull(currentSnapshot(identity.databaseId))
        val origin = synchronized(this) { requireNotNull(drafts[entryId]) }
        check(origin.isCurrent() && current.isCurrent()) { "KeePass content destination was locked" }
        val originalRecord = requireNotNull(origin.browser.entriesByIdentity[identity]?.singleOrNull())
        val currentRecord = requireNotNull(current.browser.entriesByIdentity[identity]?.singleOrNull())
        check(!currentRecord.isInRecycleBin && originalRecord.parentGroup == currentRecord.parentGroup &&
            KeePassLosslessTransfer.entriesEquivalent(originalRecord.nativeEntry, currentRecord.nativeEntry)) {
            "KeePass copied-content destination changed after its initial save"
        }
        // Advance only this unchanged destination for this explicit final publication.
        // Ordinary editor saves keep their original file revision and still reject stale drafts.
        synchronized(this) { drafts[entryId] = current }
        try {
            val row = requireNotNull(current.rows.singleOrNull { it.id == entryId }).copy(boundNoteId = commit.boundNoteId)
            saveLocked(identity.databaseId, listOf(row), mapOf(entryId to commit.fields), emptyList())
            Unit
        } catch (error: Throwable) {
            synchronized(this) { drafts[entryId] = origin }
            throw error
        }
    }

    private suspend fun saveLocked(databaseId: Long, entries: List<PasswordEntry>, fields: Map<Long, List<CustomFieldDraft>>,
                                   removedIds: List<Long>, fieldsByIndex: List<List<CustomFieldDraft>>? = null): List<PasswordEntry> {
        require(fieldsByIndex == null || fieldsByIndex.size == entries.size)
        requireReadable(databaseId)
        val snapshot = currentSnapshot(databaseId) ?: load(databaseId)
        val origins = entries.mapNotNull { drafts.editorDraft(it.id) }
        check(origins.all { it.isCurrent() }) { "KeePass draft was locked" }
        val revision = origins.firstOrNull()?.browser?.sourceRevision?.sha256 ?: snapshot.browser.sourceRevision.sha256
        check(origins.all { it.browser.sourceRevision.sha256 == revision }) { "KeePass drafts have different source revisions" }
        val prepared = entries.mapIndexed { index, row ->
            check(row.keepassDatabaseId == databaseId && row.mdbxDatabaseId == null && row.bitwardenVaultId == null) { "KeePass ownership changed" }
            val origin = drafts.editorDraft(row.id) ?: snapshot
            val identity = synchronized(this) { identities[row.id] }
            check(row.id == 0L || identity?.databaseId == databaseId) { "Stale KeePass UI entry" }
            val record = identity?.let { origin.browser.entriesByIdentity[it]?.singleOrNull() }
            check(row.id == 0L || record != null) { "KeePass entry no longer exists" }
            val uuid = record?.identity?.entryUuid ?: UUID.randomUUID()
            val parent = if (row.keepassGroupUuid != null) {
                origin.browser.groupsByIdentity[KeePassNativeGroupIdentity(databaseId, UUID.fromString(row.keepassGroupUuid))]?.singleOrNull()
                    ?: error("KeePass group is missing or ambiguous")
            } else if (!row.keepassGroupPath.isNullOrBlank()) {
                origin.browser.groups.singleOrNull { it.legacyPath == row.keepassGroupPath }
                    ?: error("KeePass group is missing or ambiguous")
            } else origin.browser.rootGroup
            val submitted = fieldsByIndex?.get(index) ?: fields[row.id]
            val tags = submitted?.filter(PasswordTags::owns)?.singleOrNull()
            val fieldDrafts = submitted?.filterNot { it === tags }?.mapIndexed { fieldIndex, field ->
                KeePassCustomFieldData(field.title, field.value, field.isProtected, fieldIndex)
            } ?: origin.customFields[row.id].orEmpty().map { KeePassCustomFieldData(it.title, it.value, it.isProtected, it.sortOrder) }
            val ssoIdentity = row.ssoRefEntryId?.takeIf(::isUiId)?.let { ref -> requireNotNull(synchronized(this) { identities[ref] }) }
            val noteIdentity = row.boundNoteId?.takeIf(::isUiId)?.let { ref -> requireNotNull(synchronized(this) { secureIdentities[ref] }) }
            check(ssoIdentity == null || ssoIdentity.databaseId == databaseId) { "KeePass SSO reference belongs to another database" }
            check(noteIdentity == null || noteIdentity.databaseId == databaseId) { "KeePass note reference belongs to another database" }
            val portableRow = row.copy(
                ssoRefEntryId = if (ssoIdentity != null) origin.browser.entriesByIdentity[ssoIdentity]?.singleOrNull()?.field("MonicaLocalId")?.rawValue?.toLongOrNull() else row.ssoRefEntryId,
                boundNoteId = if (noteIdentity != null) origin.browser.entriesByIdentity[noteIdentity]?.singleOrNull()?.field("MonicaSecureItemId")?.rawValue?.toLongOrNull() else row.boundNoteId,
            )
            val priorRow = origin.rowsById[row.id]
            val ssoUuid = ssoIdentity?.entryUuid?.toString() ?: record?.field("MonicaSsoRefEntryUuid")?.rawValue
                ?.takeIf { row.ssoRefEntryId == priorRow?.ssoRefEntryId }
            val noteUuid = noteIdentity?.entryUuid?.toString() ?: record?.field("MonicaBoundNoteUuid")?.rawValue
                ?.takeIf { row.boundNoteId == priorRow?.boundNoteId }
            KeePassMonicaPasswordDraft(uuid, record != null, parent.identity.groupUuid,
                service.buildMonicaPasswordFields(record, portableRow,
                    origin.customFields[row.id].orEmpty().map { it.title }.toSet(), fieldDrafts, ssoUuid, noteUuid),
                tags = tags?.let { PasswordTags.decode(it.value) }?.takeUnless { it == record?.tags })
        }
        val removed = synchronized(this) { removedIds.map {
            requireNotNull(identities[it]).also { identity -> check(identity.databaseId == databaseId) }.entryUuid
        }.toSet() }
        val after = commitPasswords(databaseId, prepared, removed, revision)
        return prepared.map { draft ->
            val saved = requireNotNull(after.rowsByUuid[draft.uuid.toString()])
            synchronized(this) {
                check(isPublished(after)) { "KeePass save was revoked" }
                drafts[saved.id] = after
            }
            saved
        }
    }

    /** Bind export preflight to the native revision, including fields absent from the Room-shaped row. */
    fun requireTransfer(entries: List<PasswordEntry>, removeSource: Boolean): Map<Long, String> = synchronized(this) {
        entries.groupBy { requireNotNull(it.keepassDatabaseId) }.mapValues { (databaseId, rows) ->
            requireReadable(databaseId)
            val snapshot = requireNotNull(currentSnapshot(databaseId)) { "KeePass database must be reloaded" }
            check(rows.all { get(it.id) == it }) { "KeePass selection changed; reload before transferring" }
            val selected = rows.map { requireNotNull(identities[it.id]).entryUuid }.toSet()
            snapshot.browser.entries.filter { it.identity.entryUuid in selected }.forEach(KeePassPortableFields::requireProjectable)
            KeePassTransferReferences.requireTransfer(snapshot.browser, selected, removeSource)
            snapshot.browser.sourceRevision.sha256
        }
    }

    suspend fun delete(entries: List<PasswordEntry>, recycle: Boolean,
        transferRevisions: Map<Long, String>? = null) = mutex.withLock {
        entries.groupBy { requireNotNull(it.keepassDatabaseId) }.forEach { (databaseId, rows) ->
            requireReadable(databaseId)
            val snapshot = currentSnapshot(databaseId) ?: error("KeePass database must be reloaded")
            if (transferRevisions != null) {
                check(snapshot.browser.sourceRevision.sha256 == transferRevisions[databaseId] &&
                    rows.all { get(it.id) == it }) { "KeePass source changed after copying; both copies were retained" }
            }
            val uuids = rows.map { row -> requireNotNull(synchronized(this) { identities[row.id] }).entryUuid }.toSet()
            check(rows.all { row -> synchronized(this) { identities[row.id] } ==
                KeePassNativeEntryIdentity(databaseId, UUID.fromString(row.keepassEntryUuid)) }) { "KeePass selection identity changed" }
            service.deleteNativeEntries(databaseId, uuids,
                if (recycle) KeePassNativeDeleteMode.RECYCLE_BIN else KeePassNativeDeleteMode.PERMANENT,
                snapshot.browser.sourceRevision.sha256).getOrThrow()
            load(databaseId)
        }
    }

    suspend fun moveToDatabase(row: PasswordEntry, targetId: Long, groupPath: String?) = mutex.withLock {
        val identity = requireNotNull(synchronized(this) { identities[row.id] })
        requireReadable(identity.databaseId)
        check(get(row.id) == row) { "KeePass selection changed" }
        service.moveNativeEntry(identity.databaseId, identity.entryUuid.toString(), targetId, groupPath).getOrThrow()
        load(identity.databaseId)
        load(targetId)
    }

    private fun idFor(identity: KeePassNativeEntryIdentity): Long = synchronized(this) {
        val bytes = MessageDigest.getInstance("SHA-256").digest("${identity.databaseId}:${identity.entryUuid}".toByteArray(Charsets.UTF_8))
        val id = ID_BASE or (ByteBuffer.wrap(bytes).long and (ID_BASE - 1))
        check(identities[id] == null || identities[id] == identity) { "KeePass UI identity collision" }
        identities[id] = identity
        id
    }

    suspend fun deleteHistory(historyId: Long) = mutex.withLock {
        val identity = synchronized(this) { requireNotNull(historyIdentities[historyId]) }
        requireReadable(identity.entry.databaseId)
        service.deleteNativeEntryHistory(identity.entry.databaseId, identity.entry.entryUuid,
            identity.index, identity.revision).getOrThrow()
        load(identity.entry.databaseId)
    }

    suspend fun clearHistory(entryId: Long) = mutex.withLock {
        val identity = synchronized(this) { requireNotNull(identities[entryId]) }
        requireReadable(identity.databaseId)
        var snapshot = currentSnapshot(identity.databaseId) ?: error("KeePass database must be reloaded")
        val history = snapshot.browser.entriesByIdentity[identity]?.singleOrNull()?.history.orEmpty()
        history.indices.reversed().forEach { index ->
            service.deleteNativeEntryHistory(identity.databaseId, identity.entryUuid, index,
                snapshot.browser.sourceRevision.sha256).getOrThrow()
            snapshot = load(identity.databaseId)
        }
    }

    private fun auxiliaryId(identity: KeePassNativeEntryIdentity, suffix: String): Long {
        val bytes = MessageDigest.getInstance("SHA-256").digest("${identity.databaseId}:${identity.entryUuid}:$suffix".toByteArray(Charsets.UTF_8))
        val id = ID_BASE or (ByteBuffer.wrap(bytes).long and (ID_BASE - 1))
        check(synchronized(this) { identities[id] == null }) { "KeePass UI identity collision" }
        return id
    }

    companion object {
        private const val ID_BASE = 0x4000000000000000L
        fun isUiId(id: Long): Boolean = id >= ID_BASE
        val UI_FIELDS = setOf("MonicaIsFavorite", "MonicaPasswordGroupId", "MonicaReplicaGroupId", "MonicaCustomIconType", "MonicaCustomIconValue", "MonicaIsArchived", "MonicaSortOrder", "MonicaIsGroupCover", "MonicaBoundNoteId", "MonicaPasskeyBindings", "MonicaCategoryId", "MonicaSsoRefEntryUuid", "MonicaBoundNoteUuid")
    }
}
