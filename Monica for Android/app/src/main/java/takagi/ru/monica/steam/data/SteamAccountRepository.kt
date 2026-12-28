package takagi.ru.monica.steam.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.steam.importer.SteamMaFilePayload

class SteamAccountRepository(
    private val dao: SteamAccountDao,
    private val securityManager: SecurityManager
) {
    fun observeAccounts(): Flow<List<SteamAccount>> {
        return dao.observeAccounts()
            .map { accounts -> accounts.map(::decryptEntity) }
            .flowOn(Dispatchers.Default)
    }

    suspend fun getAccounts(): List<SteamAccount> = dao.getAccounts().map(::decryptEntity)

    suspend fun getAccount(id: Long): SteamAccount? = dao.getById(id)?.let(::decryptEntity)

    suspend fun getSelectedAccount(): SteamAccount? {
        return dao.getSelected()?.let(::decryptEntity)
            ?: dao.getAccounts().firstOrNull()?.let(::decryptEntity)
    }

    suspend fun upsertFromMaFile(payload: SteamMaFilePayload, protectImport: Boolean = false): Long {
        val existing = findExistingBySteamId(payload.steamId)
        if (protectImport && existing != null) decryptEntity(existing).requireSafeMaFileImport(payload)
        val entity = encryptedPayload(payload, existing)
        val id = if (existing == null) {
            dao.insert(entity)
        } else {
            dao.update(entity)
            existing.id
        }
        if (entity.selected) dao.selectAccount(id)
        return id
    }

    private suspend fun encryptedPayload(payload: SteamMaFilePayload, existing: SteamAccountEntity?): SteamAccountEntity {
        val now = System.currentTimeMillis()
        val shouldSelect = existing?.selected ?: (dao.count() == 0)
        return SteamAccountEntity(
            id = existing?.id ?: 0L,
            steamId = encrypt(payload.steamId),
            accountName = encrypt(payload.accountName),
            displayName = encrypt(payload.displayName),
            deviceId = encrypt(payload.deviceId),
            sharedSecret = encrypt(payload.sharedSecret),
            identitySecret = payload.identitySecret?.let(::encrypt),
            revocationCode = payload.revocationCode?.let(::encrypt),
            tokenGid = payload.tokenGid?.let(::encrypt),
            accessToken = payload.accessToken?.let(::encrypt),
            refreshToken = payload.refreshToken?.let(::encrypt),
            steamLoginSecure = payload.steamLoginSecure?.let(::encrypt),
            rawSteamGuardJson = encrypt(payload.rawJson),
            selected = shouldSelect,
            sortOrder = existing?.sortOrder ?: dao.nextSortOrder(),
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
            categoryId = existing?.categoryId
        )
    }

    // One new row per enrollment. An older authenticator can have the same SteamID.
    // Retry only against the exact recovery row and never overwrite a later edit.
    internal suspend fun saveEnrollment(
        payload: SteamMaFilePayload,
        pendingId: Long?,
        pending: Boolean,
        verifiedDraft: SteamMaFilePayload? = null,
        isCurrent: () -> Boolean
    ): Long {
        suspend fun checkSession() {
            currentCoroutineContext().ensureActive()
            check(isCurrent())
        }
        checkSession()
        val previous = pendingId?.let { checkNotNull(dao.getById(it)) }
        if (previous != null) {
            val saved = decryptEntity(previous)
            check(saved.steamId == payload.steamId && saved.deviceId == payload.deviceId &&
                saved.sharedSecret == payload.sharedSecret && saved.revocationCode == payload.revocationCode &&
                saved.identitySecret == payload.identitySecret && saved.tokenGid == payload.tokenGid &&
                saved.accessToken == null && saved.refreshToken == null && saved.steamLoginSecure == null)
            val expected = if (pending) payload else checkNotNull(verifiedDraft)
            check(saved.rawSteamGuardJson == expected.rawJson && saved.displayName == expected.displayName &&
                saved.accountName == expected.accountName)
            if (pending) {
                checkSession()
                return previous.id
            }
        }
        val encrypted = encryptedPayload(payload, previous)
        checkSession()
        val id = if (previous == null) {
            dao.insertCopy(encrypted)
        } else {
            dao.completeEnrollment(previous, encrypted)
            previous.id
        }
        checkSession()
        val row = checkNotNull(dao.getById(id))
        check(row == encrypted.copy(id = id))
        val saved = decryptEntity(row)
        check(saved.steamId == payload.steamId && saved.sharedSecret == payload.sharedSecret &&
            saved.deviceId == payload.deviceId && saved.revocationCode == payload.revocationCode &&
            saved.identitySecret == payload.identitySecret && saved.rawSteamGuardJson == payload.rawJson &&
            saved.accessToken == payload.accessToken && saved.refreshToken == payload.refreshToken)
        checkSession()
        return id
    }

    suspend fun updateDisplayName(id: Long, displayName: String) {
        val existing = dao.getById(id) ?: return
        val existingPlain = decryptEntity(existing)
        dao.update(
            existing.copy(
                displayName = encrypt(displayName.trim().ifBlank { existingPlain.accountName }),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun replaceAccount(account: SteamAccount): Long {
        val existing = dao.getById(account.id) ?: return 0L
        dao.update(
            SteamAccountEntity(
                id = existing.id,
                steamId = encrypt(account.steamId),
                accountName = encrypt(account.accountName),
                displayName = encrypt(account.displayName),
                deviceId = encrypt(account.deviceId),
                sharedSecret = encrypt(account.sharedSecret),
                identitySecret = account.identitySecret?.let(::encrypt),
                revocationCode = account.revocationCode?.let(::encrypt),
                tokenGid = account.tokenGid?.let(::encrypt),
                accessToken = account.accessToken?.let(::encrypt),
                refreshToken = account.refreshToken?.let(::encrypt),
                steamLoginSecure = account.steamLoginSecure?.let(::encrypt),
                rawSteamGuardJson = encrypt(account.rawSteamGuardJson),
                selected = existing.selected,
                sortOrder = existing.sortOrder,
                createdAt = existing.createdAt,
                categoryId = existing.categoryId,
                updatedAt = System.currentTimeMillis()
            )
        )
        return existing.id
    }

    suspend fun moveToCategory(id: Long, categoryId: Long?) = dao.moveToCategory(id, categoryId)

    suspend fun insertCopy(account: SteamAccount, categoryId: Long?): Long = dao.insertCopy(
        SteamAccountEntity(
            steamId = encrypt(account.steamId), accountName = encrypt(account.accountName),
            displayName = encrypt(account.displayName), deviceId = encrypt(account.deviceId),
            sharedSecret = encrypt(account.sharedSecret), identitySecret = account.identitySecret?.let(::encrypt),
            revocationCode = account.revocationCode?.let(::encrypt), tokenGid = account.tokenGid?.let(::encrypt),
            accessToken = account.accessToken?.let(::encrypt), refreshToken = account.refreshToken?.let(::encrypt),
            steamLoginSecure = account.steamLoginSecure?.let(::encrypt),
            rawSteamGuardJson = encrypt(account.rawSteamGuardJson), categoryId = categoryId,
            sortOrder = dao.nextSortOrder(), selected = false
        )
    )

    suspend fun removeFromDevice(expected: SteamAccount, generation: Long, revoked: Boolean) {
        val row = checkNotNull(dao.getById(expected.id))
        check(decryptEntity(row) == expected)
        if (revoked) dao.deleteRevoked(row, generation) else dao.moveToTrash(row, generation)
    }

    suspend fun delete(id: Long) {
        val wasSelected = dao.getById(id)?.selected == true
        dao.deleteById(id)
        if (wasSelected) {
            dao.getAccounts().firstOrNull()?.let { dao.selectAccount(it.id) }
        }
    }

    suspend fun select(id: Long) {
        dao.selectAccount(id)
    }

    suspend fun updateSortOrders(items: List<Pair<Long, Int>>) {
        dao.updateSortOrders(items)
    }

    internal suspend fun persistRefresh(expected: SteamAccount, refreshed: SteamAccount): Boolean {
        val row = dao.getById(expected.id) ?: return false
        if (refreshed.id != expected.id || refreshed.steamId != expected.steamId ||
            decrypt(row.steamId) != expected.steamId || decrypt(row.sharedSecret) != expected.sharedSecret ||
            decrypt(row.accessToken) != expected.accessToken || decrypt(row.refreshToken) != expected.refreshToken
        ) return false
        return dao.updateSessionIfCurrent(
            row.id, row.steamId, row.accessToken, row.refreshToken,
            encrypt(requireNotNull(refreshed.accessToken)), refreshed.refreshToken?.let(::encrypt),
            refreshed.steamLoginSecure?.let(::encrypt), System.currentTimeMillis()
        ) == 1
    }

    suspend fun updateSessionTokens(
        id: Long,
        accessToken: String,
        refreshToken: String?,
        steamLoginSecure: String?
    ) {
        val existing = dao.getById(id) ?: return
        dao.update(
            existing.copy(
                accessToken = encrypt(accessToken),
                refreshToken = refreshToken?.let(::encrypt) ?: existing.refreshToken,
                steamLoginSecure = steamLoginSecure?.let(::encrypt) ?: existing.steamLoginSecure,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    private fun encrypt(value: String): String {
        return securityManager.encryptDataLegacyCompat(value)
    }

    private fun decrypt(value: String?): String? {
        return value?.let { securityManager.decryptDataIfMonicaCiphertext(it) }
    }

    private suspend fun findExistingBySteamId(steamId: String): SteamAccountEntity? {
        return dao.getAccounts().firstOrNull { entity ->
            decrypt(entity.steamId) == steamId
        }
    }

    internal fun encryptEntity(account: SteamAccount): SteamAccountEntity = SteamAccountEntity(
        id = account.id, steamId = encrypt(account.steamId), accountName = encrypt(account.accountName),
        displayName = encrypt(account.displayName), deviceId = encrypt(account.deviceId),
        sharedSecret = encrypt(account.sharedSecret), identitySecret = account.identitySecret?.let(::encrypt),
        revocationCode = account.revocationCode?.let(::encrypt), tokenGid = account.tokenGid?.let(::encrypt),
        accessToken = account.accessToken?.let(::encrypt), refreshToken = account.refreshToken?.let(::encrypt),
        steamLoginSecure = account.steamLoginSecure?.let(::encrypt), rawSteamGuardJson = encrypt(account.rawSteamGuardJson),
        selected = account.selected, sortOrder = account.sortOrder, createdAt = account.createdAt,
        updatedAt = account.updatedAt, categoryId = account.categoryId
    )

    internal fun decryptEntity(entity: SteamAccountEntity): SteamAccount {
        return SteamAccount(
            id = entity.id,
            steamId = decrypt(entity.steamId).orEmpty(),
            accountName = decrypt(entity.accountName).orEmpty(),
            displayName = decrypt(entity.displayName).orEmpty(),
            deviceId = decrypt(entity.deviceId).orEmpty(),
            sharedSecret = decrypt(entity.sharedSecret).orEmpty(),
            identitySecret = decrypt(entity.identitySecret),
            revocationCode = decrypt(entity.revocationCode),
            tokenGid = decrypt(entity.tokenGid),
            accessToken = decrypt(entity.accessToken),
            refreshToken = decrypt(entity.refreshToken),
            steamLoginSecure = decrypt(entity.steamLoginSecure),
            rawSteamGuardJson = decrypt(entity.rawSteamGuardJson).orEmpty(),
            selected = entity.selected,
            sortOrder = entity.sortOrder,
            createdAt = entity.createdAt,
            updatedAt = entity.updatedAt,
            categoryId = entity.categoryId
        )
    }
}

internal fun SteamAccount.requireSafeMaFileImport(payload: SteamMaFilePayload) {
    require(steamId == payload.steamId && sharedSecret == payload.sharedSecret &&
        (refreshToken.isNullOrBlank() || !payload.refreshToken.isNullOrBlank()) &&
        (accessToken.isNullOrBlank() || !payload.accessToken.isNullOrBlank()) &&
        (identitySecret.isNullOrBlank() || identitySecret == payload.identitySecret)
    ) { "Conflicting maFile SteamIDs" }
}
