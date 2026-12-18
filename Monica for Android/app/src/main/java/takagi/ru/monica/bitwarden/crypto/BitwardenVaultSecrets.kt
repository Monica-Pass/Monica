package takagi.ru.monica.bitwarden.crypto

import java.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.bitwarden.BitwardenVault
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager

/** The local row ID survives profile/identity changes. Portable backups get a fresh binding on import. */
internal class BitwardenVaultSecrets(private val security: SecurityManager) {
    enum class Field(val label: String) {
        ACCESS("access"), REFRESH("refresh"), MASTER("master"), ENC("enc"), MAC("mac")
    }

    private fun binding(id: Long, field: Field): String {
        require(id > 0)
        return "monica.bitwarden.v1/$id/${field.label}\n"
    }

    fun seal(id: Long, field: Field, plain: String): String {
        val generation = SecurityManager.dataReadGeneration.value
        val cipher = security.encryptData(binding(id, field) + plain)
        check(cipher.startsWith("MDK|") || cipher.startsWith("C2|"))
        check(security.isDataReadCurrent(generation))
        return PREFIX + cipher
    }

    fun open(id: Long, field: Field, value: String): String {
        require(value.startsWith(PREFIX))
        val cipher = value.removePrefix(PREFIX)
        require(cipher.startsWith("MDK|") || cipher.startsWith("C2|"))
        val plain = security.decryptData(cipher)
        val expected = binding(id, field)
        check(plain.startsWith(expected)) { "Bitwarden credential binding changed" }
        return plain.substring(expected.length)
    }

    fun accountKey(vault: BitwardenVault) = BitwardenKeyCodec.fromStorageBase64(
        open(vault.id, Field.ENC, requireNotNull(vault.encryptedEncKey)),
        open(vault.id, Field.MAC, requireNotNull(vault.encryptedMacKey))
    )

    // The existing password-encrypted ZIP format carries canonical Base64 inside each encrypted field.
    fun forBackup(id: Long, field: Field, value: String?): String? = value?.let {
        val bytes = open(id, field, it).toByteArray()
        try { Base64.getEncoder().encodeToString(bytes) } finally { bytes.fill(0) }
    }

    private fun decodeLegacy(encoded: String): String {
        val bytes = Base64.getDecoder().decode(encoded)
        return try {
            require(Base64.getEncoder().encodeToString(bytes) == encoded)
            bytes.decodeToString(throwOnInvalidSequence = true)
        } finally { bytes.fill(0) }
    }

    fun protectPortable(vault: BitwardenVault): BitwardenVault = transform(vault) { field, value ->
        val plain = decodeLegacy(value)
        seal(vault.id, field, plain).also { check(open(vault.id, field, it) == plain) }
    }

    private inline fun transform(vault: BitwardenVault, convert: (Field, String) -> String) = vault.copy(
        encryptedAccessToken = vault.encryptedAccessToken?.let { convert(Field.ACCESS, it) },
        encryptedRefreshToken = vault.encryptedRefreshToken?.let { convert(Field.REFRESH, it) },
        encryptedMasterKey = vault.encryptedMasterKey?.let { convert(Field.MASTER, it) },
        encryptedEncKey = vault.encryptedEncKey?.let { convert(Field.ENC, it) },
        encryptedMacKey = vault.encryptedMacKey?.let { convert(Field.MAC, it) }
    )

    internal fun prepareMigration(vault: BitwardenVault): BitwardenVault {
        val values = listOfNotNull(vault.encryptedAccessToken, vault.encryptedRefreshToken,
            vault.encryptedMasterKey, vault.encryptedEncKey, vault.encryptedMacKey)
        if (values.isEmpty()) return vault
        if (values.none { '|' in it }) return protectPortable(vault)
        require(values.all { it.startsWith(PREFIX) }) { "Mixed Bitwarden credential formats" }
        if (values.none { it.startsWith("BW1|C2|") } || !security.isVaultRuntimeUnlocked()) return vault
        return transform(vault) { field, value ->
            val plain = open(vault.id, field, value)
            if (value.startsWith("BW1|MDK|")) value else seal(vault.id, field, plain).also {
                check(it.startsWith("BW1|MDK|") && open(vault.id, field, it) == plain)
            }
        }
    }

    /** Encrypt off the SQL transaction. A concurrent edit, lock or logout invalidates the snapshot. */
    suspend fun migrate(database: PasswordDatabase, vault: BitwardenVault, generation: Long): BitwardenVault {
        val caller = currentCoroutineContext()
        caller.ensureActive()
        check(SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == generation)
        val prepared = prepareMigration(vault)
        if (prepared === vault) return vault
        val dao = database.bitwardenVaultDao()
        return migrationMutex.withLock {
            val latest = requireNotNull(dao.getVaultById(vault.id))
            if (latest != vault) {
                // A racing migration produces different IVs. Accept only the same authenticated data.
                fun portable(row: BitwardenVault) = transform(row) { field, value ->
                    requireNotNull(forBackup(row.id, field, value))
                }
                check(portable(latest) == portable(prepared))
            }
            checkNotNull(SessionManager.publishAtGeneration(generation) {
                database.runInTransaction<BitwardenVault> {
                    caller.ensureActive()
                    check(dao.getVaultForTransportPublication(vault.id) == latest)
                    if (latest == vault) dao.publishTransport(prepared)
                    caller.ensureActive()
                    if (latest == vault) prepared else latest
                }
            })
        }
    }

    suspend fun migrateAll(database: PasswordDatabase) {
        val generation = SessionManager.lockGeneration.value
        val vaults = try {
            database.bitwardenVaultDao().getAllVaults()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            android.util.Log.w("SensitiveMigration", "Bitwarden credential migration unavailable")
            return
        }
        for (vault in vaults) {
            if (!SessionManager.isUnlocked.value || SessionManager.lockGeneration.value != generation) return
            try {
                migrate(database, vault, generation)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                android.util.Log.w("SensitiveMigration", "Bitwarden credential migration deferred")
            }
        }
    }

    private companion object {
        const val PREFIX = "BW1|"
        val migrationMutex = Mutex()
    }
}
